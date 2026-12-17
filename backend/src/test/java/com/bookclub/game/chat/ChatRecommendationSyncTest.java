package com.bookclub.game.chat;

import com.bookclub.game.chat.ChatDtos.RecommendationCard;
import com.bookclub.game.chat.llm.LlmClient;
import com.bookclub.game.chat.llm.LlmRequest;
import com.bookclub.game.recommend.RecommendationService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 추천 대화: 카드를 먼저 고르고, LLM 에 간 프롬프트의 책과 화면에 나가는 카드가 같은지 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "book.provider=stub", "library.provider=stub"})
@ActiveProfiles("test")
class ChatRecommendationSyncTest {

    @LocalServerPort int port;
    @Autowired ObjectMapper om;
    @MockitoBean LlmClient llm;
    @MockitoBean RecommendationService recommendations;

    final HttpClient http = HttpClient.newHttpClient();
    final List<LlmRequest> sent = new ArrayList<>();
    String token;

    @BeforeEach
    void setUp() throws Exception {
        sent.clear();
        doAnswer(inv -> {
            sent.add(inv.getArgument(0));
            return "후후, 이건 꼭 읽어 봐.";
        }).when(llm).stream(any(), any());
        HttpResponse<String> signup = http.send(request("/api/auth/signup")
                .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"%s@test.com\",\"password\":\"password123\",\"nickname\":\"신입\"}"
                        .formatted(UUID.randomUUID()))).build(), HttpResponse.BodyHandlers.ofString());
        token = om.readTree(signup.body()).get("accessToken").asText();
    }

    @Test
    void 추천이면_카드의_책이_프롬프트에_들어가고_같은_카드가_나간다() throws Exception {
        when(recommendations.cardForHeroine(any(), any())).thenReturn(Optional.of(new RecommendationCard(
                "9788954681179", "밝은 밤", "최은영", null, "문학", "seoha", "증조모에서 나로 이어지는\n네 여성의 이야기")));

        String body = chat("책 한 권 추천해줘");

        assertThat(sent).singleElement().satisfies(req -> assertThat(req.systemPrompt())
                .contains("제목: 밝은 밤", "저자: 최은영", "장르: 문학", "소개: 증조모에서 나로 이어지는 네 여성의 이야기")
                .contains("이 책을 너의 말투로 추천해. 다른 책 제목은 꺼내지 마"));
        assertThat(body).contains("event:recommendation", "밝은 밤", "event:done").doesNotContain("description");
    }

    @Test
    void 소개가_없으면_소개_줄도_없다() throws Exception {
        when(recommendations.cardForHeroine(any(), any())).thenReturn(Optional.of(new RecommendationCard(
                "9788954681179", "밝은 밤", "최은영", null, "문학", "seoha", null)));

        chat("추천해줘");

        assertThat(sent.get(0).systemPrompt()).contains("제목: 밝은 밤").doesNotContain("소개:");
    }

    @Test
    void 고른_책이_없으면_제목을_지어내지_말라고_하고_일반_답장() throws Exception {
        when(recommendations.cardForHeroine(any(), any())).thenReturn(Optional.empty());

        String body = chat("추천해줘");

        assertThat(sent.get(0).systemPrompt())
                .contains("특정 책 제목이나 저자를 지어내거나 추천하지 마").doesNotContain("<book>");
        assertThat(body).contains("event:done").doesNotContain("event:recommendation", "event:error");
    }

    @Test
    void 책_고르기가_예외여도_일반_답장() throws Exception {
        when(recommendations.cardForHeroine(any(), any())).thenThrow(new IllegalStateException("timeout"));

        String body = chat("추천해줘");

        assertThat(sent.get(0).systemPrompt()).contains("특정 책 제목이나 저자를 지어내거나 추천하지 마");
        assertThat(body).contains("event:done").doesNotContain("event:recommendation", "event:error");
    }

    @Test
    void 추천이_아니면_책을_고르지도_규칙을_붙이지도_않는다() throws Exception {
        chat("오늘 뭐 읽었어?");

        verifyNoInteractions(recommendations);
        assertThat(sent.get(0).systemPrompt()).doesNotContain("[이번 답장");
    }

    private String chat(String content) throws Exception {
        HttpResponse<String> res = http.send(request("/api/chat/seoha/messages")
                .header("Authorization", "Bearer " + token).header("Accept", "text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("{\"content\":\"" + content + "\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(res.statusCode()).isEqualTo(200);
        return res.body();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json");
    }
}
