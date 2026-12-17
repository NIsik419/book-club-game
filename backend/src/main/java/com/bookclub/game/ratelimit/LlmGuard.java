package com.bookclub.game.ratelimit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * LLM 호출 제한 (메모리, 인스턴스 1개 기준). 기다리지 않고 바로 거절한다.
 * 1인 분당·하루, 서버 전체 분당. 거절된 요청은 어느 칸에서도 차감하지 않는다.
 */
@Component
public class LlmGuard {

    private static final long MINUTE_MS = 60_000;
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final RateLimitClock clock;
    private final int globalRpm;
    private final int userRpm;
    private final int userDaily;

    private final Deque<Long> global = new ArrayDeque<>();
    private final Map<Long, Usage> users = new ConcurrentHashMap<>();
    private LocalDate day;

    public LlmGuard(RateLimitClock clock,
                    @Value("${llm.global-rpm:12}") int globalRpm,
                    @Value("${llm.user-rpm:3}") int userRpm,
                    @Value("${llm.user-daily:60}") int userDaily) {
        this.clock = clock;
        this.globalRpm = globalRpm;
        this.userRpm = userRpm;
        this.userDaily = userDaily;
    }

    /** 사용자 요청 하나를 받을 수 있으면 차감하고, 아니면 {@link RateLimitedException} */
    public synchronized void acquire(Long userId) {
        Instant now = clock.now();
        long nowMs = now.toEpochMilli();
        LocalDate today = LocalDate.ofInstant(now, ZONE);
        if (!today.equals(day)) {
            // 날이 바뀌면 하루 횟수 초기화. 안 오는 사용자의 기록도 여기서 치워짐
            users.values().forEach(u -> u.today = 0);
            users.values().removeIf(u -> {
                prune(u.minute, nowMs);
                return u.minute.isEmpty();
            });
            day = today;
        }
        Usage u = users.computeIfAbsent(userId, id -> new Usage());
        prune(u.minute, nowMs);
        if (u.today >= userDaily) {
            long untilMidnight = Duration.between(now, today.plusDays(1).atStartOfDay(ZONE).toInstant()).toSeconds();
            throw RateLimitedException.tooFast(untilMidnight, "오늘 나눌 수 있는 이야기를 다 했어요. 내일 다시 와 줘요.");
        }
        if (u.minute.size() >= userRpm) {
            throw RateLimitedException.tooFast(waitSec(u.minute, nowMs), "조금 빨라요. 잠시 뒤에 다시 보내 줘요.");
        }
        takeGlobal(nowMs);
        u.minute.addLast(nowMs);
        u.today++;
    }

    /** 이미 받은 요청이 5xx 등으로 Gemini 를 한 번 더 부를 때. 서버 전체 한도만 차감 */
    public synchronized void acquireRetry() {
        takeGlobal(clock.now().toEpochMilli());
    }

    private void takeGlobal(long nowMs) {
        prune(global, nowMs);
        if (global.size() >= globalRpm) throw RateLimitedException.llmBusy(waitSec(global, nowMs));
        global.addLast(nowMs);
    }

    private static void prune(Deque<Long> window, long nowMs) {
        while (!window.isEmpty() && window.peekFirst() <= nowMs - MINUTE_MS) window.pollFirst();
    }

    private static long waitSec(Deque<Long> window, long nowMs) {
        Long oldest = window.peekFirst();
        return oldest == null ? 60 : (oldest + MINUTE_MS - nowMs + 999) / 1000;
    }

    private static final class Usage {
        final Deque<Long> minute = new ArrayDeque<>();
        int today;
    }
}
