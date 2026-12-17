package com.bookclub.game.chat;

import com.bookclub.game.affection.AffectionService;
import com.bookclub.game.chat.ChatDtos.ChatMessageResponse;
import com.bookclub.game.chat.ChatDtos.RecommendationCard;
import com.bookclub.game.chat.llm.LlmMessage;
import com.bookclub.game.chat.llm.LlmRequest;
import com.bookclub.game.chat.llm.PromptBuilder;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.HeroineService;
import com.bookclub.game.recommend.RecommendationService;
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

/**
 * 대화의 DB 부분. 스트리밍 자체는 ChatController 가 가상 스레드에서 돌림.
 * 흐름: prepare(유저 메시지 저장 + 프롬프트) → withRecommendation(추천이면 책 고르기) → LLM 스트림 → complete(히로인 메시지 저장)
 */
@lombok.extern.slf4j.Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final int HISTORY_SIZE = 20;

    private final ChatMessageRepository messageRepository;
    private final HeroineService heroineService;
    private final PromptBuilder promptBuilder;
    private final RecommendationService recommendationService;
    private final AffectionService affectionService;

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> history(Long userId, String heroineCode) {
        heroineService.requireUnlocked(userId, heroineCode);
        List<ChatMessage> recent = new ArrayList<>(messageRepository
                .findByUserIdAndHeroineCodeOrderByIdDesc(userId, heroineCode, PageRequest.of(0, 50)));
        Collections.reverse(recent);
        return recent.stream().map(ChatMessageResponse::from).toList();
    }

    /** 메시지를 저장하거나 LLM 한도를 쓰기 전에, 말 걸 수 있는 부원인지 먼저 본다 */
    @Transactional(readOnly = true)
    public void requireChattable(Long userId, String heroineCode) {
        heroineService.requireUnlocked(userId, heroineCode);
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
                wantsRecommendation(content), null);
    }

    @Transactional
    public ChatMessageResponse complete(PreparedChat prepared, String reply) {
        UserHeroine uh = heroineService.requireUnlocked(prepared.userId(), prepared.heroineCode());
        affectionService.grantDailyChat(uh); // 채팅은 하루 첫 대화에만 +1. 호감도 주 공급원은 독후감
        ChatMessage saved = messageRepository.save(
                new ChatMessage(uh.getUser(), uh.getHeroine(), ChatRole.HEROINE, reply));
        return ChatMessageResponse.from(saved);
    }

    /** 히로인 담당 장르에서 아직 서재에 없는 책 하나 (열 번 중 두세 번은 "요즘 인기"). 고르는 건 RecommendationService */
    // 트랜잭션 없음: 추천은 바깥 API 를 기다리므로 DB 커넥션을 잡고 있지 않는다
    public Optional<RecommendationCard> recommend(Long userId, String heroineCode) {
        UserHeroine uh = heroineService.requireUnlocked(userId, heroineCode);
        return recommendationService.cardForHeroine(userId, uh.getHeroine());
    }

    /**
     * 추천을 부탁한 메시지면 책을 먼저 고르고 그 책을 프롬프트에 넣는다. 못 고르면 책 제목을 지어내지 말라고 넣는다.
     * 추천이 아니면 그대로. {@link #recommend} 와 같은 이유로 트랜잭션 없음.
     */
    public PreparedChat withRecommendation(PreparedChat prepared) {
        if (!prepared.wantsRecommendation()) return prepared;
        RecommendationCard card = null;
        try {
            card = recommend(prepared.userId(), prepared.heroineCode()).orElse(null);
        } catch (RuntimeException e) {
            log.warn("chat recommendation failed, replying without a book ({})", e.getClass().getSimpleName());
        }
        String rules = card == null ? promptBuilder.noRecommendationRules()
                : promptBuilder.recommendationRules(card.title(), card.author(), card.genreName(), card.description());
        LlmRequest base = prepared.llmRequest();
        return new PreparedChat(prepared.userId(), prepared.heroineCode(),
                new LlmRequest(base.systemPrompt() + rules, base.history(), base.userMessage()), true, card);
    }

    static boolean wantsRecommendation(String content) {
        return content != null && content.contains("추천");
    }

    public record PreparedChat(Long userId, String heroineCode, LlmRequest llmRequest, boolean wantsRecommendation,
                               RecommendationCard card) {
    }
}
