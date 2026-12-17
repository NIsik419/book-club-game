package com.bookclub.game.chat.llm;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 로컬 가짜 서버로 429 즉시 거절·5xx 재시도·호출 간격·키 헤더를 확인. 실제 Gemini 는 부르지 않는다 */
class GeminiApiTest {

    static final String KEY = "test-key-should-never-leak";

    HttpServer server;
    final List<String> keyHeaders = new ArrayList<>();
    final AtomicInteger calls = new AtomicInteger();
    final List<Long> sleeps = new ArrayList<>();
    final AtomicLong fakeNow = new AtomicLong(1_000_000);

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void respond(java.util.function.IntFunction<Object[]> perCall) {
        server.createContext("/", ex -> {
            int n = calls.incrementAndGet();
            keyHeaders.add(ex.getRequestHeaders().getFirst("x-goog-api-key"));
            Object[] r = perCall.apply(n);
            byte[] body = ((String) r[1]).getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders((Integer) r[0], body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
    }

    private GeminiApi api(int maxRetries) {
        LlmProperties props = new LlmProperties("gemini", KEY, "", "http://127.0.0.1:" + server.getAddress().getPort(), 5000, maxRetries);
        MinIntervalGate gate = new MinIntervalGate(5000, fakeNow::get, ms -> {
            sleeps.add(ms);
            fakeNow.addAndGet(ms);
        });
        return new GeminiApi(props, gate, ms -> {
            sleeps.add(ms);
            fakeNow.addAndGet(ms);
        });
    }

    @Test
    void 키는_헤더로만_보내고_URL에는_없다() {
        respond(n -> new Object[]{200, "{\"ok\":true}"});
        assertThat(api(1).generate("{}")).contains("ok");
        assertThat(keyHeaders).containsExactly(KEY);
        assertThat(server.getAddress().toString()).doesNotContain(KEY);
    }

    @Test
    void 헤더만_오고_본문이_멈추면_시간_초과로_끝난다() {
        server.createContext("/", ex -> {
            ex.sendResponseHeaders(200, 0);
            ex.getResponseBody().write('{');
            ex.getResponseBody().flush();
            // 닫지 않고 둠
        });
        GeminiApi api = api(0);
        api.bodyTimeout = java.time.Duration.ofMillis(300);
        assertThatThrownBy(() -> api.generate("{}")).isInstanceOf(LlmException.class);
    }

    @Test
    void 호출_시작_간격은_5초_이상() {
        respond(n -> new Object[]{200, "{}"});
        GeminiApi api = api(0);
        api.generate("{}");
        api.generate("{}");
        api.generate("{}");
        assertThat(sleeps).hasSize(2).allMatch(ms -> ms >= 5000 - 5);
    }

    @Test
    void 간격_설정은_5초_아래로_못_내린다() {
        assertThat(new LlmProperties("gemini", KEY, "", "", 100, 3).minIntervalMs()).isEqualTo(5000);
    }

    @Test
    void 한도초과면_기다리지_않고_retryDelay를_담아_포기() {
        respond(n -> new Object[]{429, "{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"details\":[{\"retryDelay\":\"23s\"}]}}"});
        assertThatThrownBy(() -> api(3).generate("{}"))
                .isInstanceOfSatisfying(LlmException.class, e -> {
                    assertThat(e.status()).isEqualTo(429);
                    assertThat(e.retryAfterSec()).isEqualTo(24); // 23초 + 여유 1초
                });
        assertThat(calls.get()).isEqualTo(1);
        assertThat(sleeps).isEmpty();
    }

    @Test
    void 전체_한도가_차면_5xx도_재시도하지_않는다() {
        respond(n -> new Object[]{503, "{}"});
        GeminiApi api = api(3);
        api.beforeRetry = () -> {
            throw com.bookclub.game.ratelimit.RateLimitedException.llmBusy(10);
        };
        assertThatThrownBy(() -> api.generate("{}"))
                .isInstanceOf(com.bookclub.game.ratelimit.RateLimitedException.class);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void 일일_한도면_재시도_없이_포기() {
        respond(n -> new Object[]{429, "{\"error\":{\"message\":\"Quota exceeded\",\"details\":[{\"violations\":[{\"quotaId\":\"GenerateRequestsPerDayPerProjectPerModel-FreeTier\"}]}]}}"});
        assertThatThrownBy(() -> api(3).generate("{}"))
                .isInstanceOfSatisfying(LlmException.class, e -> assertThat(e.quotaExhausted()).isTrue());
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void 재시도_횟수를_넘으면_예외이고_메시지에_키가_없다() {
        respond(n -> new Object[]{503, "{\"error\":{\"message\":\"overloaded " + KEY + "\"}}"});
        assertThatThrownBy(() -> api(2).generate("{}"))
                .isInstanceOf(LlmException.class)
                .hasMessageNotContaining(KEY);
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void 잘못된_요청은_재시도하지_않는다() {
        respond(n -> new Object[]{400, "{}"});
        assertThatThrownBy(() -> api(3).generate("{}")).isInstanceOf(LlmException.class).hasMessageContaining("400");
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void 설정_toString에_키가_없다() {
        assertThat(new LlmProperties("gemini", KEY, "", "", 5000, 3).toString()).doesNotContain(KEY);
    }
}
