package com.bookclub.game.reflection;

import com.bookclub.game.chat.llm.LlmClient;
import com.bookclub.game.chat.llm.ReflectionPrompt;
import com.bookclub.game.chat.llm.StubLlmClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** LLM 이 실패해 고정 답장(FALLBACK)이 나간 독후감은 선택 전이면 다시 쓸 수 있고, 선택 뒤에는 못 쓴다 */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "recommend.popular-ratio=0"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReflectionRewriteIntegrationTest {

    static final String TEXT = "범인이 밝혀지는 순간 앞부분의 사소한 장면들이 전부 다시 읽혔다. 복선이 정말 촘촘했다.";

    @MockitoBean
    LlmClient llm;
    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    @Test
    void 고정_답장이면_다시_쓸_수_있고_정상_답장_뒤에는_막힌다() throws Exception {
        when(llm.reflect(any())).thenThrow(new IllegalStateException("LLM down"))
                .thenAnswer(inv -> new StubLlmClient().reflect(inv.<ReflectionPrompt>getArgument(0)));

        String signup = "{\"email\":\"%s@test.com\",\"password\":\"password123\",\"nickname\":\"신입\"}".formatted(UUID.randomUUID());
        String token = "Bearer " + om.readTree(mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(signup)).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
        long ub = json(post("/api/books").content("{\"isbn13\":\"9790000000021\",\"rating\":4}"), token, 201).get("userBook").get("id").asLong();
        String path = "/api/user-books/" + ub + "/reflection";

        JsonNode first = json(post(path).content("{\"text\":\"" + TEXT + "\"}"), token, 201);
        assertThat(json(get(path), token, 200).get("status").asText()).isEqualTo("FALLBACK");

        JsonNode second = json(post(path).content("{\"text\":\"" + TEXT + "\"}"), token, 201); // 같은 글이어도 sloppy 아님
        assertThat(second.get("reflectionId").asLong()).isNotEqualTo(first.get("reflectionId").asLong());
        assertThat(json(get(path), token, 200).get("status").asText()).isEqualTo("ANSWERED");

        json(post(path).content("{\"text\":\"" + TEXT + "\"}"), token, 409); // 정상 답장 뒤에는 책당 1회
    }

    JsonNode json(MockHttpServletRequestBuilder req, String token, int expected) throws Exception {
        MvcResult r = mvc.perform(req.header("Authorization", token).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().is(expected)).andReturn();
        String body = r.getResponse().getContentAsString();
        return body.isBlank() ? null : om.readTree(body);
    }
}
