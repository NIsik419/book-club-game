package com.bookclub.game.chat.llm;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** API 키 없이 SSE 흐름을 확인하기 위한 가짜 LLM. 몇 글자씩 끊어서 보냄 */
@Component
@ConditionalOnProperty(name = "llm.provider", havingValue = "stub", matchIfMissing = true)
public class StubLlmClient implements LlmClient {

    private static final List<String> REPLIES = List.of(
            "음, 그 얘기 좀 더 해줄래? 궁금해졌어.",
            "그렇구나! 그럼 다음엔 어떤 책 읽을 거야?",
            "후후, 너랑 얘기하는 거 꽤 재밌는걸.",
            "그 장면 나도 좋아해. 몇 번을 다시 읽었는지 몰라."
    );

    private final long chunkDelayMillis;

    public StubLlmClient() {
        this(30);
    }

    StubLlmClient(long chunkDelayMillis) {
        this.chunkDelayMillis = chunkDelayMillis;
    }

    @Override
    public String stream(LlmRequest request, Consumer<String> onChunk) {
        String reply = REPLIES.get(ThreadLocalRandom.current().nextInt(REPLIES.size()));
        if (request.userMessage() != null && request.userMessage().contains("추천")) {
            reply = "좋아, 내가 아끼는 책 하나 골라줄게. 아래 카드 확인해 봐!";
        }
        for (int i = 0; i < reply.length(); i += 3) {
            onChunk.accept(reply.substring(i, Math.min(reply.length(), i + 3)));
            sleep();
        }
        return reply;
    }

    private void sleep() {
        try {
            Thread.sleep(chunkDelayMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
