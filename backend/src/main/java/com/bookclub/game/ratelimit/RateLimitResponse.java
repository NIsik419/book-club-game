package com.bookclub.game.ratelimit;

/** 429 응답 본문 */
public record RateLimitResponse(String code, long retryAfterSec, String message) {
}
