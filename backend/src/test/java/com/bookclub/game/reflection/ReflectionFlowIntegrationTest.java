package com.bookclub.game.reflection;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 책 등록 → 독후감 → 고정 답장 + 선택지 3개 → 선택 → 호감도. stub LLM 이라 키 없이 돈다 */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "recommend.popular-ratio=0",
        "llm.provider=stub"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReflectionFlowIntegrationTest {

    static final String TEXT = "범인이 밝혀지는 순간 앞부분의 사소한 장면들이 전부 다시 읽혔다. 복선이 정말 촘촘했다.";

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    String token;

    @BeforeEach
    void signup() throws Exception {
        String body = "{\"email\":\"%s@test.com\",\"password\":\"password123\",\"nickname\":\"신입\"}".formatted(UUID.randomUUID());
        MvcResult res = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        token = "Bearer " + om.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void 독후감_선택_호감도_흐름() throws Exception {
        long userBookId = register("9790000000021");

        // 채린은 아직 잠겨 있어서 부장 서하가 받는다
        JsonNode reply = json(post("/api/user-books/" + userBookId + "/reflection").content("{\"text\":\"" + TEXT + "\"}"), 201);
        assertThat(reply.get("heroineCode").asText()).isEqualTo("seoha");
        assertThat(reply.get("lines")).isNotEmpty();
        assertThat(reply.get("choices")).hasSize(3);
        assertThat(reply.get("choices").get(0).has("tone")).isFalse(); // 태그는 서버에만
        assertThat(reply.get("choices").get(0).has("reaction")).isFalse();
        long reflectionId = reply.get("reflectionId").asLong();

        // 책당 1회
        json(post("/api/user-books/" + userBookId + "/reflection").content("{\"text\":\"" + TEXT + "\"}"), 409);

        JsonNode chosen = json(post("/api/reflections/" + reflectionId + "/choice").content("{\"choiceId\":1}"), 200);
        int delta = chosen.get("affectionDelta").asInt();
        assertThat(delta).isBetween(0, 6);
        assertThat(chosen.get("affectionAfter").asInt()).isEqualTo(delta);
        assertThat(chosen.get("reaction").get("text").asText()).isNotBlank();
        assertThat(chosen.get("stage").asInt()).isZero(); // 6 이하라 아직 0단계, 카드 없음
        assertThat(chosen.get("nextThreshold").asInt()).isEqualTo(10);
        assertThat(chosen.get("newCards")).isEmpty();

        // 같은 독후감에 다시 선택 불가
        json(post("/api/reflections/" + reflectionId + "/choice").content("{\"choiceId\":0}"), 409);

        JsonNode again = json(get("/api/user-books/" + userBookId + "/reflection"), 200);
        assertThat(again.get("status").asText()).isEqualTo("CHOSEN");
        assertThat(again.get("affectionDelta").asInt()).isEqualTo(delta);
    }

    @Test
    void 독후감_건너뛰기는_그책어땠어_선택지와_기본점수() throws Exception {
        long userBookId = register("9790000000021");

        JsonNode reply = json(post("/api/user-books/" + userBookId + "/reflection/skip"), 201);
        assertThat(reply.get("heroineCode").asText()).isEqualTo("seoha");
        assertThat(reply.get("skipped").asBoolean()).isTrue();
        assertThat(reply.get("lines").get(reply.get("lines").size() - 1).get("text").asText()).isEqualTo("그 책 어땠어?");
        assertThat(reply.get("choices")).hasSize(3);
        assertThat(reply.get("choices").get(0).has("tone")).isFalse();

        // 건너뛴 뒤엔 독후감도, 다시 건너뛰기도 안 됨 (책당 1회)
        json(post("/api/user-books/" + userBookId + "/reflection").content("{\"text\":\"" + TEXT + "\"}"), 409);
        json(post("/api/user-books/" + userBookId + "/reflection/skip"), 409);

        JsonNode chosen = json(post("/api/reflections/" + reply.get("reflectionId").asLong() + "/choice")
                .content("{\"choiceId\":2}"), 200);
        assertThat(chosen.get("affectionDelta").asInt()).isBetween(0, 2);
        assertThat(chosen.get("reaction").get("text").asText()).isNotBlank();

        JsonNode again = json(get("/api/user-books/" + userBookId + "/reflection"), 200);
        assertThat(again.get("skipped").asBoolean()).isTrue();
        assertThat(again.get("status").asText()).isEqualTo("CHOSEN");
    }

    @Test
    void 읽을_책은_건너뛰기도_안됨() throws Exception {
        JsonNode res = json(post("/api/books/want").content("{\"isbn13\":\"9790000000022\"}"), 201);
        json(post("/api/user-books/" + res.get("id").asLong() + "/reflection/skip"), 400);
    }

    @Test
    void 짧은_독후감은_거절() throws Exception {
        long userBookId = register("9790000000021");
        json(post("/api/user-books/" + userBookId + "/reflection").content("{\"text\":\"재밌었다\"}"), 400);
    }

    @Test
    void 하루_상한을_넘으면_쓰기_보너스만() throws Exception {
        // 서하가 받는 책을 여러 권 등록해 독후감을 쓴다. 호감도 합이 10을 넘어도 이후엔 +1씩만 올라야 함
        int total = 0;
        int lastDelta = 0;
        // 전부 서하가 받는 책: 문학 3권 + 장르 없는 책 + 에세이 1권(에세이 2권이면 지우가 해금돼 지우가 받음)
        String[] isbns = {"9790000000011", "9790000000012", "9790000000013", "9790000000091", "9790000000041"};
        for (int i = 0; i < isbns.length; i++) {
            long ub = register(isbns[i]);
            JsonNode reply = json(post("/api/user-books/" + ub + "/reflection")
                    .content("{\"text\":\"" + TEXT + " " + i + "번째 책 감상이에요.\"}"), 201);
            // 서하가 좋아하는 deep 이 어디 있는지는 숨겨져 있으니 0번 선택지로 통일
            JsonNode chosen = json(post("/api/reflections/" + reply.get("reflectionId").asLong() + "/choice")
                    .content("{\"choiceId\":0}"), 200);
            lastDelta = chosen.get("affectionDelta").asInt();
            total += lastDelta;
        }
        // 하루 상한 10. 상한은 빨라야 2권째에 차고, 그 뒤엔 쓰기 보너스 +1씩만 → 5권이면 최대 10 + 3
        assertThat(total).isLessThanOrEqualTo(10 + 3);
        assertThat(lastDelta).isBetween(0, 6);
    }

    long register(String isbn) throws Exception {
        JsonNode res = json(post("/api/books").content("{\"isbn13\":\"" + isbn + "\",\"rating\":4}"), 201);
        return res.get("userBook").get("id").asLong();
    }

    JsonNode json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, int expected) throws Exception {
        MvcResult r = mvc.perform(req.header("Authorization", token).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().is(expected)).andReturn();
        String body = r.getResponse().getContentAsString();
        return body.isBlank() ? null : om.readTree(body);
    }
}
