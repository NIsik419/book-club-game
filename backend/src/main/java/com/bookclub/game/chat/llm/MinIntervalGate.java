package com.bookclub.game.chat.llm;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * 외부 API 호출 "시작" 사이에 최소 간격을 보장한다. 여러 스레드가 몰리면 줄 서서 한 번에 하나씩 통과.
 * synchronized 대신 ReentrantLock: 가상 스레드가 sleep 하며 캐리어를 붙잡지 않게.
 */
public class MinIntervalGate {

    private final long intervalMs;
    private final LongSupplier clockMs;
    private final LongConsumer sleeperMs;
    private final ReentrantLock lock = new ReentrantLock(true);
    private long lastStartMs;
    private boolean started;

    public MinIntervalGate(long intervalMs) {
        this(intervalMs, System::currentTimeMillis, MinIntervalGate::sleep);
    }

    /** 테스트용: 시계와 sleep 을 바꿔 끼움 */
    public MinIntervalGate(long intervalMs, LongSupplier clockMs, LongConsumer sleeperMs) {
        this.intervalMs = intervalMs;
        this.clockMs = clockMs;
        this.sleeperMs = sleeperMs;
    }

    /** 간격이 찰 때까지 기다렸다가 통과 */
    public void await() {
        lock.lock();
        try {
            if (started) {
                long wait = intervalMs - (clockMs.getAsLong() - lastStartMs);
                if (wait > 0) sleeperMs.accept(wait);
            }
            started = true;
            lastStartMs = clockMs.getAsLong();
        } finally {
            lock.unlock();
        }
    }

    public static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("대기 중 인터럽트", e);
        }
    }
}
