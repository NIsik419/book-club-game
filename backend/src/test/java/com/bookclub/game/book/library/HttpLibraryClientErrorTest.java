package com.bookclub.game.book.library;

import com.bookclub.game.book.client.BookApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 정보나루가 오류를 줄 때 (승인 전 vitalizationErr, 틀린 키, HTTP 오류, 시간 초과, 빈 응답, JSON 아님)
 * 전부 키·URL 없는 BookApiException 하나로 바뀌는지 로컬 가짜 서버로 확인한다.
 * 오류 응답의 정확한 모양은 실제 호출로 아직 확인 못 해서 몇 가지 모양을 다 넣어 본다.
 */
class HttpLibraryClientErrorTest {

    private static final String KEY = "SECRET-AUTHKEY-999";

    private HttpServer server;
    private final AtomicReference<String> body = new AtomicReference<>("{}");
    private final AtomicReference<String> contentType = new AtomicReference<>("application/json;charset=UTF-8");
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicInteger delayMs = new AtomicInteger(0);
    private final AtomicInteger requests = new AtomicInteger(0);
    private HttpLibraryClient client;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool()); // 지연 요청이 다음 요청을 막지 않게
        server.createContext("/api", ex -> {
            requests.incrementAndGet();
            try {
                if (delayMs.get() > 0) Thread.sleep(delayMs.get());
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", contentType.get());
            ex.sendResponseHeaders(status.get(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) ex.getResponseBody().write(bytes);
            ex.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/api";
        client = new HttpLibraryClient(base, KEY, Duration.ofSeconds(1), Duration.ofMillis(500));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void assertFailsWithoutKey(String expectedInMessage) {
        assertThatThrownBy(() -> client.popularLoans(LocalDate.now().minusDays(30), LocalDate.now(), "8", 10))
                .isInstanceOf(BookApiException.class)
                .hasMessageContaining(expectedInMessage)
                .satisfies(e -> {
                    assertThat(e.getMessage()).doesNotContain(KEY);
                    assertThat(e.getCause()).isNull();
                });
    }

    @Test
    void 승인_전_vitalizationErr_를_200으로_줘도_오류로_본다() {
        body.set("""
                {"response":{"request":{"authKey":"%s","format":"json"},"error":"vitalizationErr"}}
                """.formatted(KEY));
        assertFailsWithoutKey("vitalizationErr");
    }

    @Test
    void errCode_errMsg_모양도_오류로_본다() {
        body.set("""
                {"response":{"errCode":"vitalizationErr","errMsg":"API 활성화 상태가 아닙니다. key=%s"}}
                """.formatted(KEY));
        assertFailsWithoutKey("오류 응답");
    }

    @Test
    void 최상위_error_객체도_오류로_본다() {
        body.set("""
                {"error":{"code":"INVALID_KEY","message":"인증키가 유효하지 않습니다"}}
                """);
        assertFailsWithoutKey("INVALID_KEY");
    }

    @Test
    void HTTP_오류는_상태코드만_남긴다() {
        status.set(500);
        body.set("server error " + KEY);
        assertFailsWithoutKey("HTTP 500");
    }

    @Test
    void 시간_초과도_예외_하나로() {
        delayMs.set(1500);
        body.set("{\"response\":{\"docs\":[]}}");
        assertFailsWithoutKey("정보나루 호출 실패");
    }

    @Test
    void 시간_초과와_5xx_는_한_번만_다시_부르고_4xx_는_다시_안_부른다() {
        delayMs.set(1500);
        assertFailsWithoutKey("정보나루 호출 실패");
        assertThat(requests.get()).isEqualTo(2);

        delayMs.set(0);
        requests.set(0);
        status.set(503);
        assertFailsWithoutKey("HTTP 503");
        assertThat(requests.get()).isEqualTo(2);

        requests.set(0);
        status.set(403);
        assertFailsWithoutKey("HTTP 403");
        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    void 연속_세_번_실패하면_서킷이_열려_네트워크_호출_없이_바로_실패한다() {
        status.set(403);
        for (int i = 0; i < 3; i++) assertFailsWithoutKey("HTTP 403");
        requests.set(0);
        status.set(200);
        assertFailsWithoutKey("잠시 중단");
        assertThat(requests.get()).isZero();
    }

    @Test
    void 빈_응답() {
        body.set("");
        assertFailsWithoutKey("정보나루");
    }

    @Test
    void JSON_이_아닌_응답_XML() {
        contentType.set("application/xml;charset=UTF-8");
        body.set("<response><error>vitalizationErr</error></response>");
        assertFailsWithoutKey("정보나루");
    }

    @Test
    void 정상_응답은_그대로_읽고_결과가_없어도_예외가_아니다() {
        body.set("""
                {"response":{"request":{"pageSize":"10"},"resultNum":0,"docs":[]}}
                """);
        assertThat(client.popularLoans(LocalDate.now().minusDays(30), LocalDate.now(), "8", 10)).isEmpty();

        body.set("""
                {"response":{"docs":[{"doc":{"bookname":"소년이 온다","isbn13":"9788936434120","error":"책 안의 같은 이름 필드"}}]}}
                """);
        assertThat(client.popularLoans(LocalDate.now().minusDays(30), LocalDate.now(), "8", 10))
                .extracting(LibraryClient.LibraryBook::isbn13).containsExactly("9788936434120");
    }

    @Test
    void errorOf_는_빈값_0_false_를_오류로_보지_않는다() throws Exception {
        ObjectMapper om = new ObjectMapper();
        assertThat(HttpLibraryClient.errorOf(om.readTree("{\"response\":{\"error\":\"\",\"errCode\":\"0\",\"errMsg\":null}}"))).isNull();
        assertThat(HttpLibraryClient.errorOf(om.readTree("[]"))).isNotNull();
    }
}
