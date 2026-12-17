package com.bookclub.game.book;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 회원가입 → 추리 책 2권 등록 → 채린 해금 → 대화(SSE) 까지 한 번에 */
// backend/.env 에 실제 키·provider 가 있어도 테스트는 항상 stub 으로 (인기 칸도 꺼서 결과 고정)
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "recommend.popular-ratio=0",
        "llm.provider=stub"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookFlowIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    String token;

    @BeforeEach
    void signup() throws Exception {
        String body = """
                {"email":"%s@test.com","password":"password123","nickname":"신입"}
                """.formatted(UUID.randomUUID());
        MvcResult res = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        token = "Bearer " + om.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void 토큰_없으면_401() throws Exception {
        mvc.perform(get("/api/heroines")).andExpect(status().isUnauthorized());
    }

    @Test
    void 가입하면_서하만_해금되고_메인이다() throws Exception {
        JsonNode heroines = getJson("/api/heroines");
        assertThat(heroines).hasSize(8);
        assertThat(heroines.get(0).get("code").asText()).isEqualTo("seoha");
        assertThat(heroines.get(0).get("unlocked").asBoolean()).isTrue();
        assertThat(heroines.get(0).get("main").asBoolean()).isTrue();
        assertThat(heroines.get(1).get("unlocked").asBoolean()).isFalse();
        assertThat(heroines.get(1).get("name").isNull()).isTrue(); // 잠긴 히로인은 이름 숨김

        JsonNode me = getJson("/api/me");
        assertThat(me.get("rank").asText()).isEqualTo("신입");
        assertThat(me.get("mainHeroineCode").asText()).isEqualTo("seoha");
    }

    @Test
    void 추리_책_두권이면_채린이_해금되고_대화할_수_있다() throws Exception {
        JsonNode search = getJson("/api/books/search?q=추리");
        assertThat(search.get("page").asInt()).isEqualTo(1);
        assertThat(search.get("isEnd").asBoolean()).isTrue();
        assertThat(search.get("items")).isNotEmpty();
        assertThat(search.get("items").get(0).get("genreCode").asText()).isEqualTo("MYSTERY");

        // 스텁 23권 기준 페이지네이션 확인 (1페이지 20권, 2페이지 3권, page>50 클램프)
        JsonNode page1 = getJson("/api/books/search?q=국내도서&page=1");
        assertThat(page1.get("page").asInt()).isEqualTo(1);
        assertThat(page1.get("isEnd").asBoolean()).isFalse();
        assertThat(page1.get("items")).hasSize(20);

        JsonNode page2 = getJson("/api/books/search?q=국내도서&page=2");
        assertThat(page2.get("page").asInt()).isEqualTo(2);
        assertThat(page2.get("isEnd").asBoolean()).isTrue();
        assertThat(page2.get("items")).hasSize(3);

        JsonNode clamped = getJson("/api/books/search?q=국내도서&page=99");
        assertThat(clamped.get("page").asInt()).isEqualTo(50);
        assertThat(clamped.get("isEnd").asBoolean()).isTrue();
        assertThat(clamped.get("items")).isEmpty();

        JsonNode first = register("9790000000021", "명탐정 최고");
        assertThat(first.get("scoreAfter").asInt()).isEqualTo(15);
        assertThat(first.get("unlockedHeroines")).isEmpty();

        // 같은 날 두 번째 책은 절반이라, 첫 책을 어제 읽은 걸로 옮겨 둔다
        jdbc.update("update user_book set read_at = dateadd('DAY', -1, read_at) where id = ?", first.get("userBook").get("id").asLong());
        JsonNode second = register("9790000000022", null);
        assertThat(second.get("scoreBefore").asInt()).isEqualTo(15);
        assertThat(second.get("scoreAfter").asInt()).isEqualTo(30);
        assertThat(second.get("unlockedHeroines").get(0).get("code").asText()).isEqualTo("chaerin");
        assertThat(second.get("unlockedHeroines").get(0).get("firstMeetStory")).isNotEmpty();

        // 같은 책 또 등록하면 409
        mvc.perform(post("/api/books").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isbn13\":\"9790000000022\",\"rating\":4}"))
                .andExpect(status().isConflict());

        // 채린과 대화: SSE 로 chunk ... done
        MvcResult async = mvc.perform(post("/api/chat/chaerin/messages").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"추리 소설 추천해줘\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        async.getAsyncResult(10_000);
        String stream = async.getResponse().getContentAsString();
        assertThat(stream).contains("event:chunk").contains("event:recommendation").contains("event:done");

        JsonNode history = getJson("/api/chat/chaerin/messages");
        assertThat(history).hasSize(2);
        assertThat(history.get(1).get("role").asText()).isEqualTo("HEROINE");
    }

    @Test
    void 잠긴_히로인과는_대화할_수_없다() throws Exception {
        mvc.perform(post("/api/chat/ara/messages").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"안녕\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 읽을_책에_담았다가_등록하면_읽은_책으로_바뀐다() throws Exception {
        mvc.perform(post("/api/books/want").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isbn13\":\"9790000000031\",\"recommendedBy\":\"seoha\"}"))
                .andExpect(status().isCreated());
        assertThat(getJson("/api/books/me?status=WANT_TO_READ")).hasSize(1);

        register("9790000000031", null);

        assertThat(getJson("/api/books/me?status=WANT_TO_READ")).isEmpty();
        assertThat(getJson("/api/books/me?status=READ")).hasSize(1);
    }

    @Test
    void 매핑없는_카테고리는_점수_없이_등록된다() throws Exception {
        JsonNode res = register("9790000000091", null);
        assertThat(res.get("pointsAdded").asInt()).isZero();
        assertThat(res.get("genreCode").isNull()).isTrue();
    }

    private JsonNode register(String isbn, String review) throws Exception {
        String body = review == null
                ? "{\"isbn13\":\"%s\",\"rating\":5}".formatted(isbn)
                : "{\"isbn13\":\"%s\",\"rating\":5,\"review\":\"%s\"}".formatted(isbn, review);
        MvcResult res = mvc.perform(post("/api/books").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return om.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode getJson(String url) throws Exception {
        MvcResult res = mvc.perform(get(url).header("Authorization", token))
                .andExpect(status().isOk())
                .andReturn();
        return om.readTree(res.getResponse().getContentAsString());
    }
}
