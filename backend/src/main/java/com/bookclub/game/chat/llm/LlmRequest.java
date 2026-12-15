package com.bookclub.game.chat.llm;

import java.util.List;

/**
 * @param systemPrompt 히로인 성격/말투 (PromptBuilder 가 만듦)
 * @param history      최근 대화 (오래된 순)
 * @param userMessage  이번에 보낸 메시지
 */
public record LlmRequest(String systemPrompt, List<LlmMessage> history, String userMessage) {
}
