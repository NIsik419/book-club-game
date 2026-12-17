package com.bookclub.game.chat.llm;

/** LLM 호출 실패. 메시지에는 키·프롬프트·요청 URL 을 넣지 않는다 */
public class LlmException extends RuntimeException {

    private final int status;
    private final boolean quotaExhausted;
    private final long retryAfterSec;

    public LlmException(String message, int status, boolean quotaExhausted) {
        this(message, status, quotaExhausted, 0);
    }

    public LlmException(String message, int status, boolean quotaExhausted, long retryAfterSec) {
        super(message);
        this.status = status;
        this.quotaExhausted = quotaExhausted;
        this.retryAfterSec = retryAfterSec;
    }

    public LlmException(String message) {
        this(message, 0, false);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
        this.status = 0;
        this.quotaExhausted = false;
        this.retryAfterSec = 0;
    }

    /** 429 일 때 다시 시도해도 되기까지 남은 초 */
    public long retryAfterSec() {
        return retryAfterSec;
    }

    public int status() {
        return status;
    }

    /** 일일 한도 소진 — 기다려도 소용없음 */
    public boolean quotaExhausted() {
        return quotaExhausted;
    }
}
