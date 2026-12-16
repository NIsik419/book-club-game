package com.bookclub.game.recommend;

import com.bookclub.game.book.library.LibraryClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 정보나루가 응답하지 않아도 추천은 전체 시간 예산 안에 온다 */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "llm.provider=stub",
        "recommend.source-timeout=700ms", "recommend.total-timeout=1500ms"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationTimeoutTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @MockitoBean
    LibraryClient libraryClient;

    @Test
    void 정보나루가_멈춰도_상한_안에_카카오로_채운다() throws Exception {
        Answer<Object> hang = inv -> {
            Thread.sleep(10_000);
            return List.of();
        };
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt())).thenAnswer(hang);
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt(), anyInt())).thenAnswer(hang);
        when(libraryClient.recommendations(anyList(), any())).thenAnswer(hang);

        String body = """
                {"email":"%s@test.com","password":"password123","nickname":"신입"}
                """.formatted(UUID.randomUUID());
        String token = "Bearer " + om.readTree(mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getContentAsString()).get("accessToken").asText();

        long start = System.nanoTime();
        JsonNode r = om.readTree(mvc.perform(get("/api/recommendations").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        long ms = (System.nanoTime() - start) / 1_000_000;

        assertThat(ms).isLessThan(3_000);
        assertThat(r.get("books").size()).isGreaterThanOrEqualTo(8);
        assertThat(r.get("popularCount").asInt()).isZero();
        assertThat(r.get("partial").asBoolean()).isTrue();
    }
}
