package com.bookclub.game.chat.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LlmConfigTest {

    final LlmConfig config = new LlmConfig();

    LlmClient pick(String provider, String key) {
        return config.llmClient(new LlmProperties(provider, key, "", "", 5000, 3), new PromptBuilder(), new ObjectMapper(),
                new com.bookclub.game.ratelimit.LlmGuard(new com.bookclub.game.ratelimit.RateLimitClock(), 12, 3, 60));
    }

    @Test
    void 키가_없으면_어떤_provider든_stub() {
        assertThat(pick("auto", "")).isInstanceOf(StubLlmClient.class);
        assertThat(pick("gemini", "  ")).isInstanceOf(StubLlmClient.class);
        assertThat(pick("stub", "k")).isInstanceOf(StubLlmClient.class);
    }

    @Test
    void 키가_있으면_auto와_gemini는_Gemini() {
        assertThat(pick("auto", "k")).isInstanceOf(GeminiLlmClient.class);
        assertThat(pick("gemini", "k")).isInstanceOf(GeminiLlmClient.class);
    }

    @Test
    void 모르는_provider는_시작_실패() {
        assertThatThrownBy(() -> pick("gpt", "k")).isInstanceOf(IllegalStateException.class);
    }
}
