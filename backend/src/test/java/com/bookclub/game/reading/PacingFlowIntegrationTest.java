package com.bookclub.game.reading;

import com.bookclub.game.affection.AffectionService;
import com.bookclub.game.affection.PacingPolicy;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 읽는 중 기록 + 주간 상한(책갈피) + 단계 날짜 조건 */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "recommend.popular-ratio=0",
        "llm.provider=stub"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PacingFlowIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    UserHeroineRepository userHeroineRepository;
    @Autowired
    AffectionService affectionService;

    String token;
    long userId;

    @BeforeEach
    void signup() throws Exception {
        String body = "{\"email\":\"%s@test.com\",\"password\":\"password123\",\"nickname\":\"신입\"}".formatted(UUID.randomUUID());
        MvcResult res = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        JsonNode t = om.readTree(res.getResponse().getContentAsString());
        token = "Bearer " + t.get("accessToken").asText();
        userId = t.get("userId").asLong();
    }

    @Test
    void 읽을_책에_오늘_읽었어_기록하면_하루_한번_점수() throws Exception {
        long mystery = want("9790000000021");
        long sf = want("9790000000031");

        // 추리 부원(채린)은 아직 잠겨 있어서 서하가 받음. 메모 5자 이상이라 +2, 추리 장르 +1
        JsonNode first = json(post("/api/books/me/" + mystery + "/logs").content("{\"memo\":\"범인이 집사 같아\"}"), 200);
        assertThat(first.get("rewarded").asBoolean()).isTrue();
        assertThat(first.get("heroineCode").asText()).isEqualTo("seoha");
        assertThat(first.get("affectionDelta").asInt()).isEqualTo(2);
        assertThat(first.get("genreCode").asText()).isEqualTo("MYSTERY");
        assertThat(first.get("genrePointsAdded").asInt()).isEqualTo(1);
        assertThat(first.get("genreScoreAfter").asInt()).isEqualTo(1);
        assertThat(first.get("logDays").asInt()).isEqualTo(1);

        // 같은 책 같은 날 또 → 이미 기록함
        JsonNode again = json(post("/api/books/me/" + mystery + "/logs").content("{}"), 200);
        assertThat(again.get("alreadyLoggedToday").asBoolean()).isTrue();
        assertThat(again.get("affectionDelta").asInt()).isZero();

        // 다른 책은 기록은 되지만 점수는 오늘 이미 받음
        JsonNode other = json(post("/api/books/me/" + sf + "/logs"), 200);
        assertThat(other.get("alreadyLoggedToday").asBoolean()).isFalse();
        assertThat(other.get("rewarded").asBoolean()).isFalse();

        JsonNode summary = json(get("/api/books/me/" + mystery + "/logs"), 200);
        assertThat(summary.get("logDays").asInt()).isEqualTo(1);
        assertThat(summary.get("loggedToday").asBoolean()).isTrue();
        assertThat(summary.get("recent").get(0).get("memo").asText()).isEqualTo("범인이 집사 같아");
    }

    @Test
    void 같은_날_두번째_책은_장르_점수_절반() throws Exception {
        assertThat(json(post("/api/books").content("{\"isbn13\":\"9790000000021\",\"rating\":4}"), 201)
                .get("pointsAdded").asInt()).isEqualTo(15);
        JsonNode second = json(post("/api/books").content("{\"isbn13\":\"9790000000022\",\"rating\":4}"), 201);
        assertThat(second.get("pointsAdded").asInt()).isEqualTo(8);
        assertThat(second.get("unlockedHeroines")).isEmpty();
    }

    @Test
    void 다_읽은_책엔_기록할_수_없다() throws Exception {
        JsonNode reg = json(post("/api/books").content("{\"isbn13\":\"9790000000021\",\"rating\":4}"), 201);
        long id = reg.get("userBook").get("id").asLong();
        mvc.perform(withAuth(post("/api/books/me/" + id + "/logs").content("{}"))).andExpect(status().isBadRequest());
    }

    @Test
    void 주간_상한을_넘친_호감도는_책갈피로_간다() throws Exception {
        UserHeroine seoha = reload();
        AffectionService.Result a = affectionService.grantReadingLog(seoha, 10, null);
        assertThat(a.granted()).isEqualTo(10);
        AffectionService.Result b = affectionService.grantReadingLog(reload(), 10, null);
        assertThat(b.granted()).isEqualTo(PacingPolicy.WEEKLY_CAP - 10);
        assertThat(b.bookmarks()).isEqualTo(10 - (PacingPolicy.WEEKLY_CAP - 10));

        JsonNode me = json(get("/api/me"), 200);
        assertThat(me.get("bookmarks").asInt()).isEqualTo(b.bookmarks());
    }

    @Test
    void 합류_3주_전엔_독서_메이트_문턱_바로_아래에서_멈춘다() {
        UserHeroine seoha = reload();
        seoha.addAffection(42);
        userHeroineRepository.save(seoha);

        AffectionService.Result r = affectionService.grantReadingLog(reload(), 5, null);
        assertThat(r.granted()).isEqualTo(2);
        assertThat(r.affectionAfter()).isEqualTo(44);
        assertThat(r.bookmarks()).isEqualTo(3);
        assertThat(r.gateOpensInDays()).isEqualTo(21);
        assertThat(r.stageUp()).isFalse();
    }

    private UserHeroine reload() {
        return userHeroineRepository.findByUserIdAndHeroineCode(userId, "seoha").orElseThrow();
    }

    private long want(String isbn) throws Exception {
        return json(post("/api/books/want").content("{\"isbn13\":\"" + isbn + "\"}"), 201).get("id").asLong();
    }

    private MockHttpServletRequestBuilder withAuth(MockHttpServletRequestBuilder b) {
        return b.header("Authorization", token).contentType(MediaType.APPLICATION_JSON);
    }

    private JsonNode json(MockHttpServletRequestBuilder b, int expected) throws Exception {
        MvcResult res = mvc.perform(withAuth(b)).andExpect(status().is(expected)).andReturn();
        return om.readTree(res.getResponse().getContentAsString());
    }
}
