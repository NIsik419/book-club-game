package com.bookclub.game.ratelimit;

import org.springframework.stereotype.Component;

import java.time.Instant;

/** 제한 계산에 쓰는 시계. 테스트에서 바꿔 끼워 시간을 흘려보낸다 */
@Component
public class RateLimitClock {

    public Instant now() {
        return Instant.now();
    }
}
