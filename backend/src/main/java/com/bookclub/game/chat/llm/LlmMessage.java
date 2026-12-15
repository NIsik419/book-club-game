package com.bookclub.game.chat.llm;

/** role: "user" | "assistant" */
public record LlmMessage(String role, String content) {
}
