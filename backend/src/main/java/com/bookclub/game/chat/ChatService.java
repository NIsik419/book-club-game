package com.bookclub.game.chat;

import com.bookclub.game.affection.AffectionService;
import com.bookclub.game.book.UserBookRepository;
import com.bookclub.game.book.client.BookApiException;
import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.book.client.BookSearchClient;
import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.PopularRecommendPolicy;
import com.bookclub.game.genre.KdcGenreMapper;
import com.bookclub.game.chat.ChatDtos.ChatMessageResponse;
import com.bookclub.game.chat.ChatDtos.RecommendationCard;
import com.bookclub.game.chat.llm.LlmMessage;
import com.bookclub.game.chat.llm.LlmRequest;
import com.bookclub.game.chat.llm.PromptBuilder;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.HeroineService;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 대화의 DB 부분. 스트리밍 자체는 ChatController 가 가상 스레드에서 돌림.
 * 흐름: prepare(유저 메시지 저장 + 프롬프트) → LLM 스트림 → complete(히로인 메시지 저장)
 */
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final int HISTORY_SIZE = 20;

    private final ChatMessageRepository messageRepository;
    private final HeroineService heroineService;
    private final PromptBuilder promptBuilder;
    private final BookSearchClient bookClient;
    private final LibraryClient libraryClient;
    private final PopularRecommendPolicy popularPolicy;
    private final UserBookRepository userBookRepository;
    private final AffectionService affectionService;

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> history(Long userId, String heroineCode) {
        heroineService.requireUnlocked(userId, heroineCode);
        List<ChatMessage> recent = new ArrayList<>(messageRepository
                .findByUserIdAndHeroineCodeOrderByIdDesc(userId, heroineCode, PageRequest.of(0, 50)));
        Collections.reverse(recent);
        return recent.stream().map(ChatMessageResponse::from).toList();
    }

    @Transactional
    public PreparedChat prepare(Long userId, String heroineCode, String content) {
        UserHeroine uh = heroineService.requireUnlocked(userId, heroineCode);
        User user = uh.getUser();
        Heroine heroine = uh.getHeroine();

        List<ChatMessage> recent = new ArrayList<>(messageRepository
                .findByUserIdAndHeroineCodeOrderByIdDesc(userId, heroineCode, PageRequest.of(0, HISTORY_SIZE)));
        Collections.reverse(recent);
        List<LlmMessage> history = recent.stream()
                .map(m -> new LlmMessage(m.getRole() == ChatRole.USER ? "user" : "assistant", m.getContent()))
                .toList();

        messageRepository.save(new ChatMessage(user, heroine, ChatRole.USER, content));
        String system = promptBuilder.systemPrompt(heroine, user.getNickname(), uh.getAffection());
        return new PreparedChat(userId, heroineCode, new LlmRequest(system, history, content),
                wantsRecommendation(content));
    }

    @Transactional
    public ChatMessageResponse complete(PreparedChat prepared, String reply) {
        UserHeroine uh = heroineService.requireUnlocked(prepared.userId(), prepared.heroineCode());
        affectionService.grantDailyChat(uh); // 채팅은 하루 첫 대화에만 +1. 호감도 주 공급원은 독후감
        ChatMessage saved = messageRepository.save(
                new ChatMessage(uh.getUser(), uh.getHeroine(), ChatRole.HEROINE, reply));
        return ChatMessageResponse.from(saved);
    }

    /** 히로인 담당 장르에서 아직 서재에 없는 책 하나 */
    @Transactional(readOnly = true)
    public Optional<RecommendationCard> recommend(Long userId, String heroineCode) {
        UserHeroine uh = heroineService.requireUnlocked(userId, heroineCode);
        Heroine heroine = uh.getHeroine();
        Set<String> mine = userBookRepository.findAllIsbnByUserId(userId);
        if (popularPolicy.usePopular(ThreadLocalRandom.current())) {
            Optional<RecommendationCard> popular = popularCard(heroine, mine);
            if (popular.isPresent()) return popular;
        }
        List<BookInfo> candidates = bookClient.searchByKeyword(heroine.getGenre().getSearchKeyword());
        return candidates.stream()
                .filter(b -> !mine.contains(b.isbn13()))
                .findFirst()
                .map(b -> new RecommendationCard(b.isbn13(), b.title(), b.author(), b.cover(),
                        heroine.getGenre().getName(), heroine.getCode()));
    }

    /**
     * "요즘 인기": 정보나루 최근 30일 인기대출 상위 10권 중 서재에 없는 책 하나.
     * 표지·제목은 카카오 검색에서 가져온다(정보나루 이미지는 저장·재배포 금지). 실패하거나 없으면 empty → 호출한 쪽이 일반 추천으로 대체.
     */
    private Optional<RecommendationCard> popularCard(Heroine heroine, Set<String> mine) {
        String kdc = KdcGenreMapper.popularKdcFor(heroine.getGenre().getCode());
        if (kdc == null) return Optional.empty();
        try {
            LocalDate today = LocalDate.now();
            List<String> isbns = new ArrayList<>(libraryClient.popularLoans(today.minusDays(30), today, kdc, 10).stream()
                    .map(LibraryClient.LibraryBook::isbn13)
                    .filter(isbn -> !mine.contains(isbn))
                    .toList());
            Collections.shuffle(isbns);
            for (String isbn : isbns) {
                Optional<BookInfo> info = bookClient.lookup(isbn);
                if (info.isPresent()) {
                    BookInfo b = info.get();
                    return Optional.of(new RecommendationCard(b.isbn13(), b.title(), b.author(), b.cover(),
                            heroine.getGenre().getName(), heroine.getCode()));
                }
            }
        } catch (BookApiException e) {
            // 인기 칸이 실패해도 추천 자체는 계속 (메시지에 키·URL 없음)
        }
        return Optional.empty();
    }

    static boolean wantsRecommendation(String content) {
        return content != null && content.contains("추천");
    }

    public record PreparedChat(Long userId, String heroineCode, LlmRequest llmRequest, boolean wantsRecommendation) {
    }
}
