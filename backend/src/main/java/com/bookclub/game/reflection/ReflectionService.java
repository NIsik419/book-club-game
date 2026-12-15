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
import com.bookclub.game.chat.llm.LlmClient;
import com.bookclub.game.chat.llm.ReflectionPrompt;
import com.bookclub.game.chat.llm.ReflectionReply;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.HeroineRepository;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import com.bookclub.game.reflection.ReflectionDtos.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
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
 * TODO: 진짜 LLM 을 붙이면 LLM 호출을 트랜잭션 밖으로 빼기.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReflectionService {

    static final int MIN_LENGTH = 20;
    static final int MAX_LENGTH = 300;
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
    private final ObjectMapper objectMapper;

    @Transactional
    public ReflectionResponse write(Long userId, Long userBookId, String rawText) {
        String text = rawText == null ? "" : rawText.strip();
        if (text.length() < MIN_LENGTH || text.length() > MAX_LENGTH) {
            throw ApiException.badRequest("REFLECTION_LENGTH", "독후감은 " + MIN_LENGTH + "~" + MAX_LENGTH + "자로 써 주세요.");
        }
        UserBook userBook = userBookRepository.findByIdAndUserId(userBookId, userId)
                .orElseThrow(() -> ApiException.notFound("USER_BOOK_NOT_FOUND", "서재에 없는 책이에요."));
        if (userBook.getStatus() != UserBookStatus.READ) {
            throw ApiException.badRequest("BOOK_NOT_READ", "다 읽은 책에만 독후감을 쓸 수 있어요.");
        }
        if (reflectionRepository.existsByUserBookId(userBookId)) {
            throw ApiException.conflict("REFLECTION_EXISTS", "이 책의 독후감은 이미 보냈어요.");
        }

        UserHeroine receiver = pickReceiver(userId, userBook.getBook());
        Heroine heroine = receiver.getHeroine();
        String hash = sha256(text);
        boolean sloppy = reflectionRepository.existsByUserIdAndTextHash(userId, hash);

        List<Tone> tones = policy.pickTones(heroine.getCode(), ThreadLocalRandom.current());
        ReflectionPrompt prompt = new ReflectionPrompt(heroine.getCode(), heroine.getName(), userBook.getBook().getTitle(),
                userBook.getRating(), text, policy.level(receiver.getAffection()), tones);
        ReflectionStatus status = ReflectionStatus.ANSWERED;
        ReflectionReply reply;
        try {
            reply = llmClient.reflect(prompt);
            validate(reply, tones);
        } catch (RuntimeException e) {
            log.warn("reflection LLM failed, using fallback", e);
            reply = fallbackReply(tones);
            status = ReflectionStatus.FALLBACK;
        }

        BookReflection saved = reflectionRepository.save(new BookReflection(userId, userBook, heroine.getCode(), text,
                hash, sloppy, status, toJson(reply), null));
        return new ReflectionResponse(saved.getId(), heroine.getCode(), reply.lines(), choiceViews(reply));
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
        double q = policy.quality(r.isSloppy(), reply.quality().specific(), reply.quality().onBook());

        AffectionService.Result result = affectionService.grantReflection(uh, policy.delta(t, f, q), r.getId());
        r.choose(choiceId, result.granted());
        AffectionStage stage = result.stageAfter();
        AffectionStage next = stage.next();
        return new ChooseResponse(choice.reaction(), result.granted(), result.affectionAfter(), result.stageUp(),
                stage.number(), stage.label(), next == null ? null : next.threshold(),
                result.newCards().stream().map(c -> cardService.ownedView(c, uh)).toList());
    }

    @Transactional(readOnly = true)
    public ReflectionDetailResponse get(Long userId, Long userBookId) {
        BookReflection r = reflectionRepository.findByUserBookIdAndUserId(userBookId, userId)
                .orElseThrow(() -> ApiException.notFound("REFLECTION_NOT_FOUND", "아직 독후감을 보내지 않았어요."));
        ReflectionReply reply = fromJson(r.getLlmOutput());
        boolean chosen = r.getStatus() == ReflectionStatus.CHOSEN;
        return new ReflectionDetailResponse(r.getId(), r.getHeroineCode(), r.getText(), r.getStatus().name(),
                reply.lines(), choiceViews(reply), r.getChosenChoiceId(),
                chosen ? reply.choices().get(r.getChosenChoiceId()).reaction() : null, r.getAffectionDelta());
    }

    /** 그 책 장르 담당 부원. 아직 잠겼거나 장르 매핑이 없으면 부장 서하 */
    private UserHeroine pickReceiver(Long userId, Book book) {
        String code = DEFAULT_HEROINE;
        if (book.getGenre() != null) {
            code = heroineRepository.findAllByOrderBySortOrderAsc().stream()
                    .filter(h -> h.getGenre().getCode().equals(book.getGenre().getCode()))
                    .map(Heroine::getCode).findFirst().orElse(DEFAULT_HEROINE);
        }
        UserHeroine uh = userHeroineRepository.findByUserIdAndHeroineCode(userId, code).orElse(null);
        if (uh == null || !uh.isUnlocked()) {
            uh = userHeroineRepository.findByUserIdAndHeroineCode(userId, DEFAULT_HEROINE)
                    .orElseThrow(() -> ApiException.notFound("HEROINE_NOT_FOUND", "그런 부원은 없어요."));
        }
        return uh;
    }

    /** lines 1~3개(각 80자 이하), 선택지 정확히 3개이고 tone 이 요청과 일치, expr 허용 목록, quality 0~2 */
    static void validate(ReflectionReply reply, List<Tone> tones) {
        if (reply == null || reply.lines() == null || reply.lines().isEmpty() || reply.lines().size() > 3) {
            throw new IllegalStateException("lines 개수가 이상함");
        }
        for (ReflectionReply.Line l : reply.lines()) {
            if (l == null || l.text() == null || l.text().isBlank() || l.text().length() > 80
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
