package com.bookclub.game.ratelimit;

import com.bookclub.game.chat.llm.LlmClient;
import com.bookclub.game.chat.llm.LlmException;
import com.bookclub.game.chat.llm.ReflectionPrompt;
import com.bookclub.game.chat.llm.StubLlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/** 호출 제한. SSE 의 상태 코드까지 봐야 해서 MockMvc 가 아니라 진짜 Tomcat 에 HTTP 로 요청한다 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "book.provider=stub", "library.provider=stub", "recommend.popular-ratio=0",
        "llm.global-rpm=5", "llm.user-rpm=3", "llm.user-daily=7", "rate-limit.auth-rpm=10"})
@ActiveProfiles("test")
class UsageGuardIntegrationTest {

    static final String TEXT = "범인이 밝혀지는 순간 앞부분의 사소한 장면들이 전부 다시 읽혔다. 복선이 정말 촘촘했다.";
    /** 한국 시간 낮 12시. 테스트마다 사흘씩 밀어서 앞 테스트의 기록이 남지 않게 한다 */
    static Instant base = Instant.parse("2030-01-01T03:00:00Z");

    @LocalServerPort int port;
    @Autowired ObjectMapper om;
    @MockitoBean RateLimitClock clock;
    @MockitoBean LlmClient llm;

    final AtomicReference<Instant> now = new AtomicReference<>();
    final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() {
        base = base.plus(Duration.ofDays(3));
        now.set(base);
        when(clock.now()).thenAnswer(inv -> now.get());
        doAnswer(inv -> "응, 듣고 있어.").when(llm).stream(any(), any());
        doAnswer(inv -> new StubLlmClient().reflect(inv.<ReflectionPrompt>getArgument(0))).when(llm).reflect(any());
    }

    // ---------- 로그인·회원가입 ----------

    @Test
    void 로그인_IP당_분당_10회를_넘으면_429_시간이_지나면_풀림() throws Exception {
        for (int i = 0; i < 10; i++) assertThat(login("203.0.113.1").statusCode()).isNotEqualTo(429);

        HttpResponse<String> blocked = login("203.0.113.1");
        assertLimited(blocked, "RATE_LIMITED");
        assertThat(om.readTree(blocked.body()).get("retryAfterSec").asLong()).isEqualTo(60);

        assertThat(login("203.0.113.2").statusCode()).isNotEqualTo(429); // 다른 IP 는 상관없음

        advance(Duration.ofSeconds(61));
        assertThat(login("203.0.113.1").statusCode()).isNotEqualTo(429);
    }

    @Test
    void 회원가입과_로그인은_같은_칸() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(signup("203.0.113.3").statusCode()).isEqualTo(201);
            assertThat(login("203.0.113.3").statusCode()).isNotEqualTo(429);
        }
        assertLimited(signup("203.0.113.3"), "RATE_LIMITED");
    }

    // ---------- 대화 ----------

    @Test
    void 대화_1인_분당_3회를_넘으면_429이고_메시지도_저장되지_않음() throws Exception {
        String token = newUser();
        for (int i = 0; i < 3; i++) assertThat(chat(token).statusCode()).isEqualTo(200);
        int saved = history(token).size();

        assertLimited(chat(token), "RATE_LIMITED");
        assertThat(history(token).size()).isEqualTo(saved);

        advance(Duration.ofSeconds(61));
        assertThat(chat(token).statusCode()).isEqualTo(200);
    }

    @Test
    void 대화_1인_하루_한도는_자정에_풀림() throws Exception {
        String token = newUser();
        for (int i = 0; i < 7; i++) {
            assertThat(chat(token).statusCode()).isEqualTo(200);
            advance(Duration.ofSeconds(61));
        }
        HttpResponse<String> blocked = chat(token);
        assertLimited(blocked, "RATE_LIMITED");
        assertThat(om.readTree(blocked.body()).get("retryAfterSec").asLong()).isGreaterThan(11 * 3600);

        now.set(base.plus(Duration.ofHours(12).plusSeconds(1))); // 한국 시간 자정 직후
        assertThat(chat(token).statusCode()).isEqualTo(200);
    }

    @Test
    void 서버_전체_분당_한도를_넘으면_LLM_BUSY_거절은_개인_횟수를_안_씀() throws Exception {
        String a = newUser(), b = newUser();
        for (int i = 0; i < 3; i++) assertThat(chat(a).statusCode()).isEqualTo(200);
        for (int i = 0; i < 2; i++) assertThat(chat(b).statusCode()).isEqualTo(200);

        assertLimited(chat(b), "LLM_BUSY");
        assertLimited(chat(b), "LLM_BUSY"); // 거절이 b 의 3회를 채웠다면 여기서 RATE_LIMITED 가 나옴

        advance(Duration.ofSeconds(61));
        assertThat(chat(b).statusCode()).isEqualTo(200);
    }

    @Test
    void Gemini가_429를_주면_대화도_HTTP_429_LLM_BUSY() throws Exception {
        String token = newUser();
        doThrow(new LlmException("Gemini 분당 한도 초과 (HTTP 429)", 429, false, 24)).when(llm).stream(any(), any());

        HttpResponse<String> res = chat(token);
        assertLimited(res, "LLM_BUSY");
        assertThat(om.readTree(res.body()).get("retryAfterSec").asLong()).isEqualTo(24);
    }

    // ---------- 독후감 ----------

    @Test
    void 우리_한도에_걸려도_독후감은_저장되고_기본_선택지() throws Exception {
        String token = newUser();
        for (int i = 0; i < 3; i++) assertThat(chat(token).statusCode()).isEqualTo(200);
        assertReflectionSavedWithDefaultChoices(token);
    }

    @Test
    void Gemini가_429여도_독후감은_저장되고_기본_선택지() throws Exception {
        String token = newUser();
        doThrow(new LlmException("Gemini 분당 한도 초과 (HTTP 429)", 429, false, 24)).when(llm).reflect(any());
        assertReflectionSavedWithDefaultChoices(token);
    }

    private void assertReflectionSavedWithDefaultChoices(String token) throws Exception {
        HttpResponse<String> registered = post("/api/books", "{\"isbn13\":\"9790000000021\",\"rating\":4}", token);
        assertThat(registered.statusCode()).isEqualTo(201);
        long id = om.readTree(registered.body()).get("userBook").get("id").asLong();
        String path = "/api/user-books/" + id + "/reflection";

        HttpResponse<String> res = post(path, "{\"text\":\"" + TEXT + "\"}", token);
        assertThat(res.statusCode()).isEqualTo(201);
        JsonNode reply = om.readTree(res.body());
        assertThat(reply.get("lines").get(reply.get("lines").size() - 1).get("text").asText()).isEqualTo("그 책 어땠어?");
        assertThat(reply.get("choices")).hasSize(3);

        JsonNode stored = om.readTree(get(path, token).body());
        assertThat(stored.get("text").asText()).isEqualTo(TEXT);
        assertThat(stored.get("status").asText()).isEqualTo("FALLBACK");
        JsonNode book = om.readTree(get("/api/books/me/" + id, token).body());
        assertThat(book.get("status").asText()).isEqualTo("READ");
        assertThat(book.get("pointsEarned").asInt()).isPositive();

        HttpResponse<String> chosen = post("/api/reflections/" + reply.get("reflectionId").asLong() + "/choice", "{\"choiceId\":0}", token);
        assertThat(chosen.statusCode()).isEqualTo(200);
        assertThat(om.readTree(chosen.body()).get("affectionDelta").asInt()).isPositive();
    }

    // ---------- 도우미 ----------

    private void assertLimited(HttpResponse<String> res, String code) throws Exception {
        assertThat(res.statusCode()).isEqualTo(429);
        assertThat(res.headers().firstValue("content-type").orElse("")).startsWith("application/json");
        JsonNode body = om.readTree(res.body());
        assertThat(body.fieldNames()).toIterable().containsExactlyInAnyOrder("code", "retryAfterSec", "message");
        assertThat(body.get("code").asText()).isEqualTo(code);
        assertThat(body.get("retryAfterSec").isIntegralNumber()).isTrue();
        assertThat(body.get("message").asText()).isNotBlank().doesNotContain("\n");
    }

    private void advance(Duration d) {
        now.updateAndGet(t -> t.plus(d));
    }

    private HttpResponse<String> login(String ip) throws Exception {
        return auth("/api/auth/login", "{\"email\":\"nobody@test.com\",\"password\":\"wrong-password\"}", ip);
    }

    private HttpResponse<String> signup(String ip) throws Exception {
        return auth("/api/auth/signup", "{\"email\":\"%s@test.com\",\"password\":\"password123\",\"nickname\":\"신입\"}"
                .formatted(UUID.randomUUID()), ip);
    }

    private HttpResponse<String> auth(String path, String json, String ip) throws Exception {
        return http.send(request(path).header("CF-Connecting-IP", ip)
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String newUser() throws Exception {
        HttpResponse<String> res = signup(UUID.randomUUID().toString());
        assertThat(res.statusCode()).isEqualTo(201);
        return om.readTree(res.body()).get("accessToken").asText();
    }

    private HttpResponse<String> chat(String token) throws Exception {
        return http.send(request("/api/chat/seoha/messages").header("Authorization", "Bearer " + token)
                .header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("{\"content\":\"안녕\"}")).build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode history(String token) throws Exception {
        return om.readTree(get("/api/chat/seoha/messages", token).body());
    }

    private HttpResponse<String> post(String path, String json, String token) throws Exception {
        return http.send(request(path).header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return http.send(request(path).header("Authorization", "Bearer " + token).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json");
    }
}
