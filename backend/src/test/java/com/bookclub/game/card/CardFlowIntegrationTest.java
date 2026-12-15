package com.bookclub.game.card;

import com.bookclub.game.affection.AffectionService;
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

/** 호감도 단계 → 카드 지급 → 획득 연출 대기열 → 도감 */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "recommend.popular-ratio=0",
        "llm.provider=stub"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CardFlowIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    UserHeroineRepository userHeroineRepository;
    @Autowired
    AffectionService affectionService;
    @Autowired
    UserCardRepository userCardRepository;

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
    void 처음엔_카드가_없고_도감은_잠긴_칸뿐() throws Exception {
        JsonNode col = json(get("/api/cards"), 200);
        assertThat(col.get("owned").asInt()).isZero();
        assertThat(col.get("total").asInt()).isEqualTo(40);
        JsonNode seoha = col.get("heroines").get(0);
        assertThat(seoha.get("heroineCode").asText()).isEqualTo("seoha");
        assertThat(seoha.get("nextThreshold").asInt()).isEqualTo(10);
        JsonNode first = seoha.get("cards").get(0);
        assertThat(first.get("owned").asBoolean()).isFalse();
        assertThat(first.get("title").isNull()).isTrue(); // 안 가진 카드는 내용 숨김
        assertThat(first.get("rarity").asText()).isEqualTo("R");
        assertThat(json(get("/api/cards/pending"), 200)).isEmpty();
    }

    @Test
    void 단계를_넘으면_그_단계_카드가_나온다() {
        UserHeroine seoha = userHeroineRepository.findByUserIdAndHeroineCode(userId, "seoha").orElseThrow();
        seoha.addAffection(8);
        userHeroineRepository.save(seoha);

        AffectionService.Result r = affectionService.grantReflection(reload("seoha"), 5, null);
        assertThat(r.granted()).isEqualTo(5);
        assertThat(r.stageUp()).isTrue();
        assertThat(r.stageAfter().number()).isEqualTo(1);
        assertThat(r.newCards()).extracting(CardDefinition::code).containsExactly("seoha-1");

        // 같은 단계 안에서 더 올라도 카드는 다시 안 나옴
        assertThat(affectionService.grantDailyChat(reload("seoha"))).isEqualTo(1);
        assertThat(affectionService.grantReflection(reload("seoha"), 3, null).newCards()).isEmpty();
        assertThat(userCardRepository.findAllByUserIdOrderByObtainedAtAscIdAsc(userId)).hasSize(1);
    }

    @Test
    void 쌓인_호감도는_도감을_열때_카드로_바뀌고_본_카드는_대기열에서_빠진다() throws Exception {
        UserHeroine seoha = reload("seoha");
        seoha.addAffection(30); // 10, 25 두 단계를 한 번에 넘음
        userHeroineRepository.save(seoha);

        JsonNode pending = json(get("/api/cards/pending"), 200);
        assertThat(pending).hasSize(2);
        assertThat(pending.get(0).get("code").asText()).isEqualTo("seoha-1");
        assertThat(pending.get(1).get("code").asText()).isEqualTo("seoha-2");
        assertThat(pending.get(0).get("isNew").asBoolean()).isTrue();
        assertThat(pending.get(0).get("title").asText()).isNotBlank();

        json(post("/api/cards/seoha-1/seen"), 204);
        json(post("/api/cards/seoha-2/seen"), 204);
        assertThat(json(get("/api/cards/pending"), 200)).isEmpty();

        JsonNode col = json(get("/api/cards"), 200);
        assertThat(col.get("owned").asInt()).isEqualTo(2); // 여러 번 불러도 중복 지급 없음
        JsonNode seohaGroup = col.get("heroines").get(0);
        assertThat(seohaGroup.get("stage").asInt()).isEqualTo(2);
        assertThat(seohaGroup.get("stageName").asText()).isEqualTo("책 친구");
        assertThat(seohaGroup.get("cards").get(1).get("isNew").asBoolean()).isFalse();
        assertThat(seohaGroup.get("cards").get(2).get("owned").asBoolean()).isFalse();
    }

    @Test
    void 없는_카드는_본_표시_불가() throws Exception {
        json(post("/api/cards/seoha-5/seen"), 404);
    }

    @Test
    void 부원_상태에_단계가_나온다() throws Exception {
        JsonNode list = json(get("/api/heroines"), 200);
        assertThat(list.get(0).get("stage").asInt()).isZero();
        assertThat(list.get(0).get("nextStageAt").asInt()).isEqualTo(10);
    }

    UserHeroine reload(String code) {
        return userHeroineRepository.findByUserIdAndHeroineCode(userId, code).orElseThrow();
    }

    JsonNode json(MockHttpServletRequestBuilder req, int expected) throws Exception {
        MvcResult r = mvc.perform(req.header("Authorization", token).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().is(expected)).andReturn();
        String body = r.getResponse().getContentAsString();
        return body.isBlank() ? null : om.readTree(body);
    }
}
