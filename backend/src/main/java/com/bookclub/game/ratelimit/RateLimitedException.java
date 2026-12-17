package com.bookclub.game.ratelimit;

/** 호출 제한에 걸림. GlobalExceptionHandler 가 429 로 바꾼다 */
public class RateLimitedException extends RuntimeException {

    private final String code;
    private final long retryAfterSec;

    private RateLimitedException(String code, long retryAfterSec, String message) {
        super(message);
        this.code = code;
        this.retryAfterSec = Math.max(1, retryAfterSec);
    }

    /** 서버 전체 한도 또는 Gemini 쪽 429 */
    public static RateLimitedException llmBusy(long retryAfterSec) {
        return new RateLimitedException("LLM_BUSY", retryAfterSec, "지금 부원들이 좀 바빠요. 잠시 뒤에 다시 말 걸어 줘요.");
    }

    /** 이 사용자(또는 IP)의 한도 */
    public static RateLimitedException tooFast(long retryAfterSec, String message) {
        return new RateLimitedException("RATE_LIMITED", retryAfterSec, message);
    }

    public String code() {
        return code;
    }

    public long retryAfterSec() {
        return retryAfterSec;
    }
}
