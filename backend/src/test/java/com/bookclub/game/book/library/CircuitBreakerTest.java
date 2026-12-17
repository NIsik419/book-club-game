package com.bookclub.game.book.library;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class CircuitBreakerTest {

    private static final class Manual extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void 연속_실패면_열리고_시간이_지나면_한_번_시험해_본다() {
        Manual clock = new Manual();
        CircuitBreaker breaker = new CircuitBreaker(3, Duration.ofSeconds(90), clock);

        breaker.failure();
        breaker.failure();
        breaker.success(); // 중간에 성공하면 다시 처음부터
        breaker.failure();
        breaker.failure();
        assertThat(breaker.tryAcquire()).isTrue();
        assertThat(breaker.failure()).isTrue(); // 세 번째 연속 실패로 열림
        assertThat(breaker.tryAcquire()).isFalse();

        clock.now = clock.now.plusSeconds(91);
        assertThat(breaker.tryAcquire()).isTrue();
        assertThat(breaker.tryAcquire()).isFalse(); // 시험 호출은 하나만
        breaker.failure();
        assertThat(breaker.tryAcquire()).isFalse();

        clock.now = clock.now.plusSeconds(91);
        assertThat(breaker.tryAcquire()).isTrue();
        breaker.success();
        assertThat(breaker.tryAcquire()).isTrue();
    }
}
