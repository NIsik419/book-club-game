package com.bookclub.game.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record SendMessageRequest(@NotBlank @Size(max = 500) String content) {
    }

    public record ChatMessageResponse(Long id, String role, String content, LocalDateTime createdAt) {
        public static ChatMessageResponse from(ChatMessage m) {
            return new ChatMessageResponse(m.getId(), m.getRole().name(), m.getContent(), m.getCreatedAt());
        }
    }

    /** 대화 중 히로인이 건네는 추천 카드 → "읽을 책"에 담기 */
    /** description 은 LLM 프롬프트용이라 응답 JSON 에는 안 나간다 */
    public record RecommendationCard(String isbn13, String title, String author, String coverUrl,
                                     String genreName, String recommendedBy,
                                     @com.fasterxml.jackson.annotation.JsonIgnore String description) {
    }
}
