package com.bookclub.game.chat.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * llm.provider 로 구현체를 고른다. 키(LLM_API_KEY)가 없으면 어떤 값이든 Stub 으로 돌아간다.
 * 키 값은 로그에 남기지 않고 "있음/없음"만 적는다.
 */
@Slf4j
@Configuration
public class LlmConfig {

    @Bean
    public LlmClient llmClient(LlmProperties props, PromptBuilder promptBuilder, ObjectMapper objectMapper,
                               com.bookclub.game.ratelimit.LlmGuard guard) {
        switch (props.provider()) {
            case "stub" -> {
                log.info("LLM: stub");
                return new StubLlmClient();
            }
            case "auto", "gemini" -> {
                if (!props.hasKey()) {
                    if ("gemini".equals(props.provider())) {
                        log.warn("llm.provider=gemini 인데 LLM_API_KEY 가 비어 있어 stub 으로 동작합니다");
                    } else {
                        log.info("LLM: LLM_API_KEY 없음 → stub");
                    }
                    return new StubLlmClient();
                }
                log.info("LLM: Gemini {} (키 있음, 호출 간격 {}초 이상)", props.model(), props.minIntervalMs() / 1000);
                GeminiApi api = new GeminiApi(props);
                api.beforeRetry = guard::acquireRetry;
                return new GeminiLlmClient(api, promptBuilder, objectMapper);
            }
            default -> throw new IllegalStateException("알 수 없는 llm.provider: " + props.provider() + " (auto|gemini|stub)");
        }
    }
}
