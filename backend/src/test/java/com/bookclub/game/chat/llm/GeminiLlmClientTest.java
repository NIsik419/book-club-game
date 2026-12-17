package com.bookclub.game.chat.llm;

import com.bookclub.game.affection.Tone;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiLlmClientTest {

    final ObjectMapper om = new ObjectMapper();
    HttpServer server;
    String lastBody;
    String lastPath;
    String responseBody;
    String contentType = "application/json";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            lastPath = ex.getRequestURI().toString();
            lastBody = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] b = responseBody.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("content-type", contentType);
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    GeminiLlmClient client() {
        LlmProperties props = new LlmProperties("gemini", "k", "", "http://127.0.0.1:" + server.getAddress().getPort(), 5000, 0);
        return new GeminiLlmClient(new GeminiApi(props), new PromptBuilder(), om);
    }

    static String wrap(String text) {
        return "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":" + quote(text) + "}]}}]}";
    }

    static String wrap(String text, String finishReason) {
        return "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":" + quote(text) + "}]},\"finishReason\":\"" + finishReason + "\"}]}";
    }

    static String quote(String s) {
        try {
            return new ObjectMapper().writeValueAsString(s);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static final String REPLY = """
            {"lines":[{"expr":"serious","text":"결론. 복선은 공정했어."},{"expr":"weird","text":"근거는?"}],
             "stance":"공정한 단서","quality":2,
             "choices":[{"tone":"challenge","text":"우연 아닐까?","reaction":{"expr":"normal","text":"반례 하나."}},
                        {"tone":"deep","text":"동기가 무서웠어","reaction":{"expr":"smile","text":"그게 핵심이지."}},
                        {"tone":"personal","text":"밤새 읽었어","reaction":{"expr":"shy","text":"…그래."}}]}
            """;

    @Test
    void 독후감_답장을_ReflectionReply로_읽고_모르는_expr은_normal로() {
        responseBody = wrap("```json\n" + REPLY + "\n```");
        ReflectionReply r = client().reflect(PromptBuilderTest.prompt("chaerin", "한채린", "복선이 촘촘했다.", null, null));

        assertThat(r.lines()).extracting(ReflectionReply.Line::expr).containsExactly("serious", "normal");
        assertThat(r.choices()).extracting(ReflectionReply.Choice::tone).containsExactly(Tone.CHALLENGE, Tone.DEEP, Tone.PERSONAL);
        assertThat(r.quality()).isEqualTo(new ReflectionReply.Quality(2, 2));
        assertThat(lastPath).contains("/v1beta/models/gemini-3.5-flash-lite:generateContent").doesNotContain("key=");
    }

    @Test
    void 요청에_JSON_스키마와_프롬프트가_들어간다() throws IOException {
        responseBody = wrap(REPLY);
        client().reflect(PromptBuilderTest.prompt("chaerin", "한채린", "복선이 촘촘했다.", null, null));
        JsonNode body = om.readTree(lastBody);
        assertThat(body.at("/generationConfig/responseMimeType").asText()).isEqualTo("application/json");
        assertThat(body.at("/generationConfig/responseSchema/properties/choices/minItems").asInt()).isEqualTo(3);
        assertThat(body.at("/contents/0/parts/0/text").asText()).contains("[말투 시트]").contains("복선이 촘촘했다.");
        assertThat(lastBody).doesNotContain("google_search"); // 그라운딩(별도 과금 가능)은 쓰지 않는다
    }

    @Test
    void 모르는_tone이면_예외() {
        responseBody = wrap(REPLY.replace("\"deep\"", "\"angry\""));
        assertThatThrownBy(() -> client().reflect(PromptBuilderTest.prompt("chaerin", "한채린", "복선이 촘촘했다.", null, null)))
                .isInstanceOf(LlmException.class);
    }

    @Test
    void 채팅은_SSE_조각을_onChunk로_흘리고_전체를_돌려준다() throws IOException {
        contentType = "text/event-stream";
        responseBody = "data: " + wrap("안녕, ") + "\n\n" + "data: " + wrap("신입.", "STOP") + "\n\n";
        List<String> chunks = new ArrayList<>();
        LlmRequest req = new LlmRequest("SYSTEM", List.of(new LlmMessage("assistant", "먼저 한 말"), new LlmMessage("user", "이전"),
                new LlmMessage("assistant", "대답")), "지금 질문");

        String all = client().stream(req, chunks::add);

        assertThat(all).isEqualTo("안녕, 신입.");
        assertThat(chunks).containsExactly("안녕, ", "신입.");
        assertThat(lastPath).contains(":streamGenerateContent?alt=sse");
        JsonNode body = om.readTree(lastBody);
        assertThat(body.at("/systemInstruction/parts/0/text").asText()).isEqualTo("SYSTEM");
        assertThat(body.at("/contents/0/role").asText()).isEqualTo("user");   // 맨 앞 assistant 턴은 뺌
        assertThat(body.at("/contents/1/role").asText()).isEqualTo("model");
        assertThat(body.at("/contents/2/parts/0/text").asText()).isEqualTo("지금 질문");
    }

    private String streamOf(String... events) {
        contentType = "text/event-stream";
        StringBuilder sb = new StringBuilder();
        for (String e : events) sb.append("data: ").append(e).append("\n\n");
        responseBody = sb.toString();
        return client().stream(new LlmRequest("S", List.of(), "q"), c -> {});
    }

    @Test
    void SAFETY로_문장_중간에_끝나면_완성된_답으로_치지_않는다() {
        assertThatThrownBy(() -> streamOf(wrap("야야, 답답해서 "), wrap("못 살겠", "SAFETY")))
                .isInstanceOf(LlmException.class).hasMessageContaining("SAFETY");
    }

    @Test
    void finishReason_없이_스트림이_끝나면_완성된_답으로_치지_않는다() {
        assertThatThrownBy(() -> streamOf(wrap("있잖아, 넌 평소에")))
                .isInstanceOf(LlmException.class);
    }

    @Test
    void MAX_TOKENS면_끝난_문장까지만_돌려준다() {
        assertThat(streamOf(wrap("나는 이 책이 좋더라. 있잖아, "), wrap("넌 평소에", "MAX_TOKENS")))
                .isEqualTo("나는 이 책이 좋더라.");
    }

    @Test
    void STOP이면_문장부호가_없어도_그대로() {
        assertThat(streamOf(wrap("그건 나도 좋아 ㅋㅋ", "STOP"))).isEqualTo("그건 나도 좋아 ㅋㅋ");
    }

    @Test
    void 빈_스트림은_예외() {
        contentType = "text/event-stream";
        responseBody = "";
        assertThatThrownBy(() -> client().stream(new LlmRequest("S", List.of(), "q"), c -> {})).isInstanceOf(LlmException.class);
    }
}
