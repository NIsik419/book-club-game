package com.bookclub.game.chat;

import com.bookclub.game.book.UserBookRepository;
import com.bookclub.game.book.aladin.AladinBook;
import com.bookclub.game.book.aladin.AladinClient;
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

import java.util.ArrayList;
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
    private final AladinClient aladinClient;
    private final UserBookRepository userBookRepository;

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
        uh.addAffection(1); // 대화할 때마다 호감도 +1 (임시 규칙)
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
        List<AladinBook> candidates = aladinClient.search(heroine.getGenre().getSearchKeyword());
        return candidates.stream()
                .filter(b -> !mine.contains(b.isbn13()))
                .findFirst()
                .map(b -> new RecommendationCard(b.isbn13(), b.title(), b.author(), b.cover(),
                        heroine.getGenre().getName(), heroine.getCode()));
    }

    static boolean wantsRecommendation(String content) {
        return content != null && content.contains("추천");
    }

    public record PreparedChat(Long userId, String heroineCode, LlmRequest llmRequest, boolean wantsRecommendation) {
    }
}
