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

    /**
     * 독후감 답장 (스트리밍 없이 JSON 한 번). 대사 1~3줄 + prompt.tones 순서대로 선택지 3개.
     * 형식이 틀리면 호출한 쪽(ReflectionService)이 검증해서 고정 답장으로 대체함.
     */
    ReflectionReply reflect(ReflectionPrompt prompt);
}
