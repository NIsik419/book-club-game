package com.bookclub.game.book.library;

import com.bookclub.game.book.client.BookApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.bookclub.game.chat.llm.LlmClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 정보나루가 매번 오류를 줘도(승인 전 vitalizationErr 등) 게임이 멈추지 않는지:
 * "요즘 인기" 칸은 건너뛰고 카카오(여기선 stub) 검색 추천으로, 책 등록의 장르 보완은 키워드 판별로 이어진다.
 */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "recommend.popular-ratio=1",
        "llm.provider=stub"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LibraryFallbackIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    @MockitoBean
    LibraryClient libraryClient;
    @MockitoSpyBean
    LlmClient llmClient;

    String token;

    @BeforeEach
    void setUp() throws Exception {
        BookApiException down = new BookApiException("정보나루 오류 응답(/loanItemSrch): error=vitalizationErr");
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt())).thenThrow(down);
        when(libraryClient.detail(anyString())).thenThrow(down);
        when(libraryClient.keywords(anyString())).thenThrow(down);
        when(libraryClient.recommendations(any(), any())).thenThrow(down);

        // MockMvc 응답은 스레드에 안전하지 않다: 컨트롤러가 돌아오기 전에 스트리밍 스레드가 쓰면 가끔
        // ConcurrentModificationException 이 나서, 테스트에서만 스트림 시작을 살짝 늦춘다
        doAnswer(inv -> {
            Thread.sleep(300);
            return inv.callRealMethod();
        }).when(llmClient).stream(any(), any());

        String body = """
                {"email":"%s@test.com","password":"password123","nickname":"신입"}
                """.formatted(UUID.randomUUID());
        MvcResult res = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        token = "Bearer " + om.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void 인기_칸이_실패해도_일반_추천으로_이어진다() throws Exception {
        MvcResult async = mvc.perform(post("/api/chat/seoha/messages").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"책 추천해줘\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        async.getAsyncResult(10_000);
        String stream = async.getResponse().getContentAsString();

        assertThat(stream).contains("event:recommendation").contains("event:done").doesNotContain("event:error");
        verify(libraryClient, atLeastOnce()).popularLoans(any(), any(), nullable(String.class), anyInt());
    }

    @Test
    void 장르_보완이_실패해도_책_등록은_된다() throws Exception {
        // 카테고리 매핑이 없는 책 → 등록 때 정보나루 상세를 부르는데 그게 실패해도 201
        mvc.perform(post("/api/books").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isbn13\":\"9790000000091\",\"rating\":5}"))
                .andExpect(status().isCreated());
        verify(libraryClient, atLeastOnce()).detail("9790000000091");
    }
}
