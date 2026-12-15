package com.bookclub.game.chat.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * llm.* 설정. 키는 환경변수 LLM_API_KEY 에서만 들어온다.
 *
 * @param provider      auto(키 있으면 gemini, 없으면 stub) | gemini(키 없으면 경고 후 stub) | stub
 * @param apiKey        Gemini API 키 (무료 티어 키). toString 에 안 나온다
 * @param model         비어 있으면 {@value #DEFAULT_MODEL}
 * @param baseUrl       테스트에서 로컬 서버로 바꾸는 용도
 * @param minIntervalMs 호출 시작 간격 하한. 무료 티어 분당 15회 대비 5초 밑으로는 못 내림
 * @param maxRetries    429·5xx 재시도 횟수
 */
@ConfigurationProperties(prefix = "llm")
public record LlmProperties(String provider, String apiKey, String model, String baseUrl,
                            long minIntervalMs, int maxRetries) {

    public static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    public static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com";
    public static final long MIN_INTERVAL_FLOOR_MS = 5_000;

    public LlmProperties {
        provider = provider == null || provider.isBlank() ? "auto" : provider.strip().toLowerCase();
        apiKey = apiKey == null ? "" : apiKey.strip();
        model = model == null || model.isBlank() ? DEFAULT_MODEL : model.strip();
        baseUrl = baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl.strip().replaceAll("/+$", "");
        minIntervalMs = Math.max(MIN_INTERVAL_FLOOR_MS, minIntervalMs);
        maxRetries = Math.max(0, Math.min(maxRetries, 5));
    }

    public boolean hasKey() {
        return !apiKey.isEmpty();
    }

    /** 레코드 기본 toString 은 apiKey 를 찍으니 막는다 */
    @Override
    public String toString() {
        return "LlmProperties[provider=" + provider + ", model=" + model + ", hasKey=" + hasKey() + "]";
    }
}
