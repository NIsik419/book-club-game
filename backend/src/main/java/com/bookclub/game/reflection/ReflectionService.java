package com.bookclub.game.reflection;

import com.bookclub.game.affection.AffectionPolicy;
import com.bookclub.game.affection.AffectionService;
import com.bookclub.game.affection.AffectionStage;
import com.bookclub.game.card.CardService;
import com.bookclub.game.affection.Tone;
import com.bookclub.game.book.Book;
import com.bookclub.game.book.UserBook;
import com.bookclub.game.book.UserBookRepository;
import com.bookclub.game.book.UserBookStatus;
import com.bookclub.game.book.card.BookCard;
import com.bookclub.game.book.card.BookCardSource;
import com.bookclub.game.chat.llm.LlmClient;
import com.bookclub.game.chat.llm.ReflectionPrompt;
import com.bookclub.game.chat.llm.ReflectionReply;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.HeroineRepository;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import com.bookclub.game.reflection.ReflectionDtos.*;
import com.bookclub.game.user.User;
import com.bookclub.game.user.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

/**
 * 독후감 → 부원 답장 + 선택지 3개 → 선택 → 서버 규칙으로 호감도.
 * LLM 은 대사와 선택지 문장만 쓰고 호감도 숫자는 정하지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReflectionService {

    static final int MIN_LENGTH = 20;
    static final int MAX_LENGTH = 300;
    static final int MAX_LINE_LENGTH = 120;
    private static final String DEFAULT_HEROINE = "seoha";
    private static final Set<String> EXPRESSIONS = Set.of("normal", "smile", "surprised", "shy", "serious", "tired", "excited");

    private final BookReflectionRepository reflectionRepository;
    private final UserBookRepository userBookRepository;
    private final HeroineRepository heroineRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final AffectionPolicy policy;
    private final AffectionService affectionService;
    private final CardService cardService;
    private final LlmClient llmClient;
    private final BookCardSource bookCardSource;
    private final com.bookclub.game.book.debate.DebateCardService debateCardService;
    private final UserRepository userRepository;
    private final TransactionTemplate tx;
    private final com.bookclub.game.heroine.BookReceiverPicker receiverPicker;
    private final ObjectMapper objectMapper;
    private final com.bookclub.game.ratelimit.LlmGuard llmGuard;

    /**
     * LLM 호출(호출 간격 5초 + 429 재시도로 몇 초~1분)이 DB 트랜잭션·커넥션을 붙잡지 않게 세 단계로 나눈다:
     * ① 검증·수신 부원 결정(트랜잭션) → ② 책 카드 조회 + LLM(트랜잭션 밖) → ③ 저장(트랜잭션).
     */
    public ReflectionResponse write(Long userId, Long userBookId, String rawText) {
        String text = rawText == null ? "" : rawText.strip();
        if (text.length() < MIN_LENGTH || text.length() > MAX_LENGTH) {
            throw ApiException.badRequest("REFLECTION_LENGTH", "독후감은 " + MIN_LENGTH + "~" + MAX_LENGTH + "자로 써 주세요.");
        }
        Draft draft = tx.execute(s -> prepare(userId, userBookId, text));

        ReflectionStatus status = ReflectionStatus.ANSWERED;
        ReflectionReply reply;
        try {
            llmGuard.acquire(userId);
            reply = llmClient.reflect(withBookCard(draft.prompt(), draft.isbn13()));
            validate(reply, draft.tones());
        } catch (RuntimeException e) {
            log.warn("reflection LLM failed, using fallback ({})", e.getClass().getSimpleName());
            reply = isRateLimited(e) ? busyReply(draft.prompt().bookTitle(), draft.tones()) : fallbackReply(draft.tones());
            status = ReflectionStatus.FALLBACK;
        }

        ReflectionReply finalReply = reply;
        ReflectionStatus finalStatus = status;
        try {
            return tx.execute(s -> {
                BookReflection old = reflectionRepository.findByUserBookId(userBookId).orElse(null);
                if (old != null) {
                    if (old.getStatus() != ReflectionStatus.FALLBACK) {
                        throw ApiException.conflict("REFLECTION_EXISTS", "이 책의 독후감은 이미 보냈어요.");
                    }
                    reflectionRepository.delete(old); // 고정 답장이던 독후감을 새 답장으로 교체 (unique user_book_id)
                    reflectionRepository.flush();
                }
                UserBook userBook = userBookRepository.findByIdAndUserId(userBookId, userId)
                        .orElseThrow(() -> ApiException.notFound("USER_BOOK_NOT_FOUND", "서재에 없는 책이에요."));
                BookReflection saved = reflectionRepository.saveAndFlush(new BookReflection(userId, userBook,
                        draft.prompt().heroineCode(), text, draft.hash(), draft.sloppy(), finalStatus, toJson(finalReply), null));
                return new ReflectionResponse(saved.getId(), draft.prompt().heroineCode(), false, finalReply.lines(),
                        choiceViews(finalReply));
            });
        } catch (DataIntegrityViolationException e) { // 답장을 기다리는 사이 같은 독후감이 먼저 저장됨 (unique user_book_id)
            throw ApiException.conflict("REFLECTION_EXISTS", "이 책의 독후감은 이미 보냈어요.");
        }
    }

    private ReflectionPrompt withBookCard(ReflectionPrompt prompt, String isbn13) {
        if (!llmClient.usesBookCard()) return prompt;
        BookCard card = bookCardSource.find(prompt.bookTitle(), prompt.bookAuthor()).orElse(null);
        return new ReflectionPrompt(prompt.heroineCode(), prompt.heroineName(), prompt.genreName(), prompt.nickname(),
                prompt.bookTitle(), prompt.bookAuthor(), prompt.rating(), prompt.reflectionText(),
                prompt.affectionLevel(), prompt.tones(), card, prompt.bookDescription(),
                debateCardService.getOrCreate(isbn13, prompt.bookTitle(), prompt.bookAuthor(), prompt.bookDescription())
                        .orElse(null));
    }

    private static boolean isRateLimited(RuntimeException e) {
        return e instanceof com.bookclub.game.ratelimit.RateLimitedException
                || e instanceof com.bookclub.game.chat.llm.LlmException l && l.status() == 429;
    }

    /** LLM 한도로 답장을 못 받았을 때: "그 책 어땠어?" 기본 선택지. 독후감은 썼으니 점수는 고정 답장과 같은 중간값 */
    static ReflectionReply busyReply(String bookTitle, List<Tone> tones) {
        ReflectionReply base = skipReply(bookTitle, tones);
        return new ReflectionReply(base.lines(), base.choices(), new ReflectionReply.Quality(1, 1));
    }

    /**
     * 독후감 없이 넘어가기. LLM 은 안 부르고(무료 한도 아낌) 고정 "그 책 어땠어?" 대사 + 선택지 3개.
     * 받는 부원·말투 3개 고르는 규칙은 독후감과 같고, 호감도는 {@link AffectionPolicy#skipDelta} 로 기본 점수만.
     */
    @Transactional
    public ReflectionResponse skip(Long userId, Long userBookId) {
        UserBook userBook = userBookRepository.findByIdAndUserId(userBookId, userId)
                .orElseThrow(() -> ApiException.notFound("USER_BOOK_NOT_FOUND", "서재에 없는 책이에요."));
        if (userBook.getStatus() != UserBookStatus.READ) {
            throw ApiException.badRequest("BOOK_NOT_READ", "다 읽은 책에만 독후감을 쓸 수 있어요.");
        }
        BookReflection existing = reflectionRepository.findByUserBookId(userBookId).orElse(null);
        if (existing != null) {
            if (existing.getStatus() != ReflectionStatus.FALLBACK) {
                throw ApiException.conflict("REFLECTION_EXISTS", "이 책의 독후감은 이미 보냈어요.");
            }
            reflectionRepository.delete(existing);
            reflectionRepository.flush();
        }
        UserHeroine receiver = pickReceiver(userId, userBook.getBook());
        List<Tone> tones = policy.pickTones(receiver.getHeroine().getCode(), ThreadLocalRandom.current());
        ReflectionReply reply = skipReply(userBook.getBook().getTitle(), tones);
        try {
            BookReflection saved = reflectionRepository.saveAndFlush(
                    BookReflection.skipped(userId, userBook, receiver.getHeroine().getCode(), toJson(reply)));
            return new ReflectionResponse(saved.getId(), saved.getHeroineCode(), true, reply.lines(), choiceViews(reply));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("REFLECTION_EXISTS", "이 책의 독후감은 이미 보냈어요.");
        }
    }

    private record Draft(ReflectionPrompt prompt, List<Tone> tones, String hash, boolean sloppy, String isbn13) {
    }

    private Draft prepare(Long userId, Long userBookId, String text) {
        UserBook userBook = userBookRepository.findByIdAndUserId(userBookId, userId)
                .orElseThrow(() -> ApiException.notFound("USER_BOOK_NOT_FOUND", "서재에 없는 책이에요."));
        if (userBook.getStatus() != UserBookStatus.READ) {
            throw ApiException.badRequest("BOOK_NOT_READ", "다 읽은 책에만 독후감을 쓸 수 있어요.");
        }
        // LLM 실패로 고정 답장(FALLBACK)이 나간 독후감은 아직 선택 전이면 다시 쓸 수 있다
        BookReflection existing = reflectionRepository.findByUserBookId(userBookId).orElse(null);
        if (existing != null && existing.getStatus() != ReflectionStatus.FALLBACK) {
            throw ApiException.conflict("REFLECTION_EXISTS", "이 책의 독후감은 이미 보냈어요.");
        }

        UserHeroine receiver = pickReceiver(userId, userBook.getBook());
        Heroine heroine = receiver.getHeroine();
        String hash = sha256(text);
        // 다시 쓰는 경우 대체될 옛 독후감과 같은 글이라고 sloppy 로 보지 않는다
        boolean sloppy = existing == null ? reflectionRepository.existsByUserIdAndTextHash(userId, hash)
                : reflectionRepository.existsByUserIdAndTextHashAndIdNot(userId, hash, existing.getId());

        List<Tone> tones = policy.pickTones(heroine.getCode(), ThreadLocalRandom.current());
        String nickname = userRepository.findById(userId).map(User::getNickname).orElse("신입");
        Book book = userBook.getBook();
        ReflectionPrompt prompt = new ReflectionPrompt(heroine.getCode(), heroine.getName(), heroine.getGenre().getName(),
                nickname, book.getTitle(), book.getAuthor(), userBook.getRating(), text,
                policy.level(receiver.getAffection()), tones, null, book.getDescription());
        return new Draft(prompt, tones, hash, sloppy, book.getIsbn13());
    }

    @Transactional
    public ChooseResponse choose(Long userId, Long reflectionId, int choiceId) {
        BookReflection r = reflectionRepository.findByIdAndUserId(reflectionId, userId)
                .orElseThrow(() -> ApiException.notFound("REFLECTION_NOT_FOUND", "독후감을 찾을 수 없어요."));
        if (r.getStatus() == ReflectionStatus.CHOSEN) {
            throw ApiException.conflict("ALREADY_CHOSEN", "이미 선택했어요.");
        }
        ReflectionReply reply = fromJson(r.getLlmOutput());
        if (choiceId < 0 || choiceId >= reply.choices().size()) {
            throw ApiException.badRequest("INVALID_CHOICE", "없는 선택지예요.");
        }
        ReflectionReply.Choice choice = reply.choices().get(choiceId);

        UserHeroine uh = userHeroineRepository.findByUserIdAndHeroineCode(userId, r.getHeroineCode())
                .orElseThrow(() -> ApiException.notFound("HEROINE_NOT_FOUND", "그런 부원은 없어요."));
        Book book = r.getUserBook().getBook();
        String bookGenre = book.getGenre() == null ? null : book.getGenre().getCode();
        int t = policy.toneWeight(r.getHeroineCode(), choice.tone());
        double f = policy.bookFit(uh.getHeroine().getGenre().getCode(), bookGenre, false); // TODO: 그 히로인이 추천한 책이면 1.8
        int raw = r.isSkipped() ? policy.skipDelta(t, f)
                : policy.delta(t, f, policy.quality(r.isSloppy(), reply.quality().specific(), reply.quality().onBook()));

        AffectionService.Result result = affectionService.grantReflection(uh, raw, r.getId());
        r.choose(choiceId, result.granted());
        AffectionStage stage = result.stageAfter();
        AffectionStage next = stage.next();
        return new ChooseResponse(choice.reaction(), result.granted(), result.affectionAfter(), result.stageUp(),
                stage.number(), stage.label(), next == null ? null : next.threshold(),
                result.newCards().stream().map(c -> cardService.ownedView(c, uh)).toList(),
                result.bookmarks(), result.gateOpensInDays());
    }

    @Transactional(readOnly = true)
    public ReflectionDetailResponse get(Long userId, Long userBookId) {
        BookReflection r = reflectionRepository.findByUserBookIdAndUserId(userBookId, userId)
                .orElseThrow(() -> ApiException.notFound("REFLECTION_NOT_FOUND", "아직 독후감을 보내지 않았어요."));
        ReflectionReply reply = fromJson(r.getLlmOutput());
        boolean chosen = r.getStatus() == ReflectionStatus.CHOSEN;
        return new ReflectionDetailResponse(r.getId(), r.getHeroineCode(), r.isSkipped(), r.getText(), r.getStatus().name(),
                reply.lines(), choiceViews(reply), r.getChosenChoiceId(),
                chosen ? reply.choices().get(r.getChosenChoiceId()).reaction() : null, r.getAffectionDelta());
    }

    /** 그 책 장르 담당 부원. 아직 잠겼거나 장르 매핑이 없으면 부장 서하 */
    private UserHeroine pickReceiver(Long userId, Book book) {
        return receiverPicker.pick(userId, book);
    }

    /** lines 1~4개(각 120자 이하, v2 프롬프트 규칙), 선택지 정확히 3개이고 tone 이 요청과 일치, expr 허용 목록, quality 0~2 */
    static void validate(ReflectionReply reply, List<Tone> tones) {
        if (reply == null || reply.lines() == null || reply.lines().isEmpty() || reply.lines().size() > 4) {
            throw new IllegalStateException("lines 개수가 이상함");
        }
        for (ReflectionReply.Line l : reply.lines()) {
            if (l == null || l.text() == null || l.text().isBlank() || l.text().length() > MAX_LINE_LENGTH
                    || !EXPRESSIONS.contains(l.expr())) {
                throw new IllegalStateException("line 형식이 이상함");
            }
        }
        if (reply.choices() == null || reply.choices().size() != 3) {
            throw new IllegalStateException("선택지는 3개여야 함");
        }
        for (int i = 0; i < 3; i++) {
            ReflectionReply.Choice c = reply.choices().get(i);
            if (c == null || c.tone() != tones.get(i) || c.text() == null || c.text().isBlank()
                    || c.reaction() == null || c.reaction().text() == null || !EXPRESSIONS.contains(c.reaction().expr())) {
                throw new IllegalStateException("선택지 형식이 이상함");
            }
        }
        if (reply.quality() == null || reply.quality().specific() < 0 || reply.quality().specific() > 2
                || reply.quality().onBook() < 0 || reply.quality().onBook() > 2) {
            throw new IllegalStateException("quality 범위가 이상함");
        }
    }

    /** LLM 실패 시 대체: 히로인 상관없이 쓰는 고정 답장. 호감도 계산은 똑같이 함 (quality 중간값) */
    static ReflectionReply fallbackReply(List<Tone> tones) {
        List<ReflectionReply.Choice> choices = tones.stream().map(t -> new ReflectionReply.Choice(t, switch (t) {
            case DEEP -> "그 부분이 오래 남았어.";
            case QUESTION -> "너는 어떻게 읽었어?";
            case PLAYFUL -> "솔직히 좀 웃겼어 ㅋㅋ";
            case PERSONAL -> "읽다가 내 생각이 났어.";
            case CHALLENGE -> "난 조금 다르게 읽었어.";
        }, new ReflectionReply.Line("normal", "그렇구나. 얘기해 줘서 고마워."))).toList();
        return new ReflectionReply(List.of(new ReflectionReply.Line("smile", "독후감 잘 읽었어. 고마워!")),
                choices, new ReflectionReply.Quality(1, 1));
    }

    /** 독후감 없이 넘어갈 때 쓰는 고정 답장. 선택지는 말투마다 한 문장 */
    static ReflectionReply skipReply(String bookTitle, List<Tone> tones) {
        List<ReflectionReply.Choice> choices = tones.stream().map(t -> switch (t) {
            case DEEP -> new ReflectionReply.Choice(t, "생각할 거리가 많은 책이었어.",
                    new ReflectionReply.Line("smile", "그치? 다음에 시간 될 때 어떤 부분이 남았는지 꼭 들려줘."));
            case QUESTION -> new ReflectionReply.Choice(t, "너도 이 책 읽어 봤어?",
                    new ReflectionReply.Line("normal", "응, 나도 읽어 봤어. 같이 얘기해 보면 재밌겠다."));
            case PLAYFUL -> new ReflectionReply.Choice(t, "솔직히 반은 졸면서 읽었어 ㅋㅋ",
                    new ReflectionReply.Line("surprised", "에이, 그래도 끝까지 읽은 게 어디야."));
            case PERSONAL -> new ReflectionReply.Choice(t, "읽다 보니 내 얘기 같더라.",
                    new ReflectionReply.Line("shy", "그런 책 만나면 좀 오래 남지. 말해 줘서 고마워."));
            case CHALLENGE -> new ReflectionReply.Choice(t, "기대보다는 좀 별로였어.",
                    new ReflectionReply.Line("serious", "그럴 수도 있지. 어디가 아쉬웠는지는 궁금하네."));
        }).toList();
        String title = bookTitle == null || bookTitle.isBlank() ? "그 책" : "『" + bookTitle + "』";
        return new ReflectionReply(List.of(new ReflectionReply.Line("smile", title + " 다 읽었구나!"),
                new ReflectionReply.Line("normal", "그 책 어땠어?")), choices, new ReflectionReply.Quality(0, 0));
    }

    private static List<ChoiceView> choiceViews(ReflectionReply reply) {
        return IntStream.range(0, reply.choices().size())
                .mapToObj(i -> new ChoiceView(i, reply.choices().get(i).text())).toList();
    }

    private String toJson(ReflectionReply reply) {
        try {
            return objectMapper.writeValueAsString(reply);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private ReflectionReply fromJson(String json) {
        try {
            return objectMapper.readValue(json, ReflectionReply.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
