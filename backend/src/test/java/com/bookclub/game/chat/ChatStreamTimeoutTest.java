package com.bookclub.game.chat;

import com.bookclub.game.chat.llm.LlmClient;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/** 답장 도중 SSE 시간 제한에 걸리면, 반쪽 문장만 남기고 조용히 닫지 말고 error 이벤트를 보내야 한다 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "book.provider=stub", "library.provider=stub", "chat.sse-timeout=1s"})
@ActiveProfiles("test")
class ChatStreamTimeoutTest {

    @LocalServerPort int port;
    @Autowired ObjectMapper om;
    @MockitoBean LlmClient llm;

    @Test
    void 답장_도중_시간_초과면_error_이벤트() throws Exception {
        doAnswer(inv -> {
            inv.<Consumer<String>>getArgument(1).accept("있잖아, 넌 평소에");
            Thread.sleep(6000);
            return "있잖아, 넌 평소에 뭘 읽어?";
        }).when(llm).stream(any(), any());

        HttpClient http = HttpClient.newHttpClient();
        HttpResponse<String> signup = http.send(request("/api/auth/signup")
                .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"%s@test.com\",\"password\":\"password123\",\"nickname\":\"신입\"}"
                        .formatted(UUID.randomUUID()))).build(), HttpResponse.BodyHandlers.ofString());
        String token = om.readTree(signup.body()).get("accessToken").asText();

        HttpResponse<String> res = http.send(request("/api/chat/seoha/messages")
                .header("Authorization", "Bearer " + token).header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("{\"content\":\"안녕\"}")).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("넌 평소에").doesNotContain("event:done").contains("event:error");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json");
    }
}
