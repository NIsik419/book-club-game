package com.bookclub.game.card;

import com.bookclub.game.heroine.UserHeroineRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 도감 조회 쿼리 수는 부원·카드 수에 비례해 늘지 않는다 (N+1 방지) */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CardQueryCountTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    UserHeroineRepository userHeroineRepository;
    @Autowired
    TransactionTemplate tx;
    @Autowired
    EntityManagerFactory emf;

    @Test
    void 호감도가_높아도_도감은_쿼리_몇_번() throws Exception {
        String body = """
                {"email":"%s@test.com","password":"password123","nickname":"신입"}
                """.formatted(UUID.randomUUID());
        JsonNode auth = om.readTree(mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andReturn().getResponse().getContentAsString());
        String token = "Bearer " + auth.get("accessToken").asText();
        long userId = auth.get("userId").asLong();
        tx.executeWithoutResult(s -> userHeroineRepository.findAllByUserId(userId).forEach(uh -> {
            uh.unlock();
            uh.addAffection(1000);
        }));

        mvc.perform(get("/api/cards").header("Authorization", token)).andExpect(status().isOk()); // 카드 지급
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        mvc.perform(get("/api/cards").header("Authorization", token)).andExpect(status().isOk());

        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(4);
    }
}
