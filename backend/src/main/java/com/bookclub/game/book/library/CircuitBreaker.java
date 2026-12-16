package com.bookclub.game.book.library;

import java.time.Clock;
import java.time.Duration;

/**
 * 아주 단순한 서킷브레이커. 연속 threshold 번 실패하면 openFor 동안 닫지 않고 호출을 막는다.
 * 시간이 지나면 한 번만 시험 삼아 통과시키고, 성공하면 정상으로, 실패하면 다시 openFor 동안 막는다.
 */
final class CircuitBreaker {

    private final int threshold;
    private final long openMillis;
    private final Clock clock;

    private int failures;
    private long openUntil;

    CircuitBreaker(int threshold, Duration openFor, Clock clock) {
        this.threshold = Math.max(1, threshold);
        this.openMillis = openFor.toMillis();
        this.clock = clock;
    }

    synchronized boolean tryAcquire() {
        if (failures < threshold) return true;
        long now = clock.millis();
        if (now < openUntil) return false;
        openUntil = now + openMillis; // 시험 호출 하나만 통과. 결과가 올 때까지 나머지는 계속 막음
        return true;
    }

    synchronized void success() {
        failures = 0;
    }

    /** @return 이번 실패로 막 열렸으면 true (로그용) */
    synchronized boolean failure() {
        if (failures < threshold) failures++;
        if (failures < threshold) return false;
        boolean justOpened = clock.millis() >= openUntil;
        openUntil = clock.millis() + openMillis;
        return justOpened;
    }
}
