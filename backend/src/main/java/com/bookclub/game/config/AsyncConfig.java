package com.bookclub.game.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Configuration
public class AsyncConfig {

    /** SSE 채팅 스트리밍용. Java 21 가상 스레드라 대기 많은 LLM 호출에 적합 */
    @Bean(destroyMethod = "shutdown")
    public ExecutorService chatStreamExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }

    /**
     * 추천의 바깥 API 호출 전용. 가상 스레드지만 동시에 16개, 대기 500개로 제한해서
     * 느린 외부 서버에 요청이 끝없이 쌓이지 않게 한다 (넘치면 그 조회만 건너뜀).
     */
    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService recommendExecutor() {
        return new ThreadPoolExecutor(16, 16, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(500),
                Thread.ofVirtual().name("recommend-", 0).factory());
    }
}
