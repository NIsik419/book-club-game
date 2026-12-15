package com.bookclub.game.chat.llm;

import java.util.function.Consumer;

/**
 * LLM 추상화. 지금은 {@link StubLlmClient} 하나.
 * 나중에 GeminiLlmClient(Flash-Lite) 나 ClaudeLlmClient(Haiku) 를 만들고
 * llm.provider 값으로 골라 쓰면 됨.
 */
public interface LlmClient {

    /**
     * 응답을 조각(token/chunk) 단위로 onChunk 에 흘려보내고, 다 끝나면 전체 텍스트를 반환.
     * 블로킹 호출이라 가상 스레드 위에서 돌림.
     */
    String stream(LlmRequest request, Consumer<String> onChunk);
}
