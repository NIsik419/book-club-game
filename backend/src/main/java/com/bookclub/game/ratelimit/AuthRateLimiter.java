package com.bookclub.game.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 로그인·회원가입을 합쳐 IP당 분당 N회 (메모리, 인스턴스 1개 기준) */
@Component
public class AuthRateLimiter implements HandlerInterceptor, WebMvcConfigurer {

    private static final long MINUTE_MS = 60_000;

    private final RateLimitClock clock;
    private final int perMinute;
    private final String clientIpHeader;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private volatile long nextSweepMs;

    public AuthRateLimiter(RateLimitClock clock,
                           @Value("${rate-limit.auth-rpm:10}") int perMinute,
                           @Value("${rate-limit.client-ip-header:CF-Connecting-IP}") String clientIpHeader) {
        this.clock = clock;
        this.perMinute = perMinute;
        this.clientIpHeader = clientIpHeader.strip();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/auth/login", "/api/auth/signup");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"POST".equals(request.getMethod())) return true;
        long now = clock.now().toEpochMilli();
        sweep(now);
        long[] retryAfterSec = {0};
        hits.compute(clientIp(request), (ip, window) -> {
            Deque<Long> w = window == null ? new ArrayDeque<>() : window;
            prune(w, now);
            if (w.size() >= perMinute) {
                retryAfterSec[0] = w.isEmpty() ? 60 : (w.peekFirst() + MINUTE_MS - now + 999) / 1000;
            } else {
                w.addLast(now);
            }
            return w;
        });
        if (retryAfterSec[0] > 0) {
            throw RateLimitedException.tooFast(retryAfterSec[0], "시도가 너무 많아요. 잠시 뒤에 다시 해 줘요.");
        }
        return true;
    }

    /** 프록시(Render, cloudflared) 뒤에서는 remoteAddr 이 전부 같아서 프록시가 넣어 주는 헤더를 먼저 본다 */
    private String clientIp(HttpServletRequest request) {
        if (!clientIpHeader.isEmpty()) {
            String value = request.getHeader(clientIpHeader);
            if (value != null && !value.isBlank()) return value.strip();
        }
        return request.getRemoteAddr();
    }

    private void sweep(long now) {
        if (now < nextSweepMs) return;
        nextSweepMs = now + MINUTE_MS;
        for (String ip : hits.keySet()) {
            hits.computeIfPresent(ip, (k, w) -> {
                prune(w, now);
                return w.isEmpty() ? null : w;
            });
        }
    }

    private static void prune(Deque<Long> window, long now) {
        while (!window.isEmpty() && window.peekFirst() <= now - MINUTE_MS) window.pollFirst();
    }
}
