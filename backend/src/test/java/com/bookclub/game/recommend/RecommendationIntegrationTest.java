package com.bookclub.game.recommend;

import com.bookclub.game.book.client.BookApiException;
import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/recommendations: 정보나루는 목(mock), 카카오는 stub */
@SpringBootTest(properties = {"book.provider=stub", "library.provider=stub", "llm.provider=stub"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    RecommendationService service;

    @MockitoBean
    LibraryClient libraryClient;

    String token;
    Long userId;

    static LibraryBook lb(String isbn, String title, String author, String classNo, int rank) {
        return new LibraryBook(isbn, title, author, "출판사", "2021", classNo, "문학 > 일본문학 > 소설", 1000 - rank, rank);
    }

    @BeforeEach
    void setUp() throws Exception {
        service.clearCaches();
        String body = """
                {"email":"%s@test.com","password":"password123","nickname":"신입"}
                """.formatted(UUID.randomUUID());
        MvcResult res = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        JsonNode auth = om.readTree(res.getResponse().getContentAsString());
        token = "Bearer " + auth.get("accessToken").asText();
        userId = auth.get("userId").asLong();
    }

    private JsonNode recommend() throws Exception {
        MvcResult res = mvc.perform(get("/api/recommendations").header("Authorization", token))
                .andExpect(status().isOk()).andReturn();
        return om.readTree(res.getResponse().getContentAsString());
    }

    private void register(String isbn, int rating) throws Exception {
        mvc.perform(post("/api/books").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"isbn13\":\"" + isbn + "\",\"rating\":" + rating + "}")).andExpect(status().isCreated());
    }

    @Test
    void 열_권이고_인기_칸은_취향_칸에_안_섞인다() throws Exception {
        // 최근 30일 인기(요즘 인기 후보) — 문학(8) 쪽
        List<LibraryBook> recent = List.of(lb("pop1", "요즘 인기 추리", "인기작가1", "833.6", 1),
                lb("pop2", "요즘 인기 소설", "인기작가2", "813.7", 2), lb("pop3", "요즘 인기 SF 우주", "인기작가3", "823.7", 3));
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt())).thenReturn(recent);
        // 1년 인기대출 1~100위: 추리 소설 (pop1 도 1년 목록 상위에 있음)
        List<LibraryBook> pool = new ArrayList<>();
        pool.add(lb("pop1", "요즘 인기 추리", "인기작가1", "833.6", 1));
        IntStream.rangeClosed(2, 100).forEach(i -> pool.add(lb("m" + i, "추리 사건 " + i, "추리작가" + i, "833.6", i)));
        when(libraryClient.popularLoans(any(), any(), eq("8"), eq(1), anyInt())).thenReturn(pool);
        when(libraryClient.recommendations(anyList(), any())).thenReturn(List.of(
                lb("mania1", "잘린 머리처럼 불길한 것", "미쓰다 신조", "833.6", 0)));

        register("9790000000023", 5); // 용의자 X의 헌신 (추리) 5점 → 추리 점수 + 마니아 추천 기준
        JsonNode r = recommend();
        JsonNode books = r.get("books");

        assertThat(books.size()).isEqualTo(10);
        Set<String> isbns = new HashSet<>();
        books.forEach(b -> isbns.add(b.get("isbn13").asText()));
        assertThat(isbns).hasSize(10).doesNotContain("9790000000023"); // 중복 없음, 서재 책 없음
        int popular = r.get("popularCount").asInt();
        assertThat(popular).isBetween(2, 3);

        List<JsonNode> taste = new ArrayList<>(), pop = new ArrayList<>();
        books.forEach(b -> (b.get("slot").asText().equals("POPULAR") ? pop : taste).add(b));
        assertThat(pop).hasSize(popular).allSatisfy(b -> assertThat(b.get("isbn13").asText()).startsWith("pop"));
        assertThat(taste).noneMatch(b -> b.get("isbn13").asText().startsWith("pop"));
        // 1년 목록 상위 10%(1~10위)는 취향 칸에 안 나옴
        assertThat(taste).noneMatch(b -> Set.of("m2", "m3", "m5", "m9", "m10").contains(b.get("isbn13").asText()));
        // 마니아 추천이 이유와 함께 들어옴
        assertThat(taste).anySatisfy(b -> {
            assertThat(b.get("isbn13").asText()).isEqualTo("mania1");
            assertThat(b.get("reason").asText()).contains("용의자 X의 헌신");
            assertThat(b.get("genreCode").asText()).isEqualTo("MYSTERY");
        });
        verify(libraryClient).recommendations(eq(List.of("9790000000023")), eq(LibraryClient.RecommendType.MANIA));
        // 추리 부원(채린)이 아직 잠겨 있으면 부장이 추천
        taste.stream().filter(b -> "MYSTERY".equals(b.get("genreCode").asText()))
                .forEach(b -> assertThat(b.get("recommendedBy").asText()).isIn("seoha", "chaerin"));
    }

    @Test
    void 정보나루가_다_실패해도_카카오로_채운다() throws Exception {
        BookApiException down = new BookApiException("정보나루 오류 응답(/loanItemSrch): error=vitalizationErr");
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt())).thenThrow(down);
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt(), anyInt())).thenThrow(down);
        when(libraryClient.recommendations(anyList(), any())).thenThrow(down);
        when(libraryClient.detail(anyString())).thenThrow(down);
        when(libraryClient.keywords(anyString())).thenThrow(down);

        register("9790000000021", 4);
        JsonNode r = recommend();
        assertThat(r.get("popularCount").asInt()).isZero();
        assertThat(r.get("books").size()).isGreaterThanOrEqualTo(8);
        r.get("books").forEach(b -> assertThat(b.get("slot").asText()).isEqualTo("TASTE"));
    }

    @Test
    void 결과는_유저별로_10분_캐시되고_책을_등록하면_다시_계산한다() throws Exception {
        String first = token;
        JsonNode a = recommend();
        assertThat(recommend()).isEqualTo(a); // 무작위 추첨인데도 같으면 캐시

        setUp(); // 다른 유저
        String isbn = a.get("books").get(0).get("isbn13").asText();
        register(isbn, 5);
        assertThat(isbns(recommend())).doesNotContain(isbn); // 남의 캐시를 받지 않음

        token = first;
        register(isbn, 5);
        assertThat(isbns(recommend())).doesNotContain(isbn); // 서재가 바뀌면 새로 계산
    }

    private static List<String> isbns(JsonNode response) {
        List<String> out = new ArrayList<>();
        response.get("books").forEach(b -> out.add(b.get("isbn13").asText()));
        return out;
    }

    @Test
    void 최근_30일_안에_추천한_책은_다시_안_나온다() throws Exception {
        List<LibraryBook> pool = IntStream.rangeClosed(1, 100)
                .mapToObj(i -> lb("p" + i, "소설 " + (char) ('가' + i * 28), "작가" + i, "813.7", i)).toList();
        when(libraryClient.popularLoans(any(), any(), eq("8"), eq(1), anyInt())).thenReturn(pool);

        List<String> first = isbns(recommend());
        service.clearCaches(); // 10분 결과 캐시가 끝난 상황
        List<String> second = isbns(recommend());

        assertThat(second).hasSize(10).doesNotContainAnyElementsOf(first);
    }

    @Test
    void 후보가_다_최근_추천이면_다시_내서_칸을_채운다() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(isbns(recommend()).size()).isGreaterThanOrEqualTo(8);
            service.clearCaches();
        }
    }

    @Test
    void 같은_요청을_또_해도_정보나루는_캐시에서() throws Exception {
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt())).thenReturn(List.of());
        when(libraryClient.popularLoans(any(), any(), nullable(String.class), anyInt(), anyInt())).thenReturn(List.of());
        // 인기 칸 수(2~3)가 무작위라 칸 배분이 달라지지 않게 같은 시드로 두 번
        service.recommend(userId, new java.util.Random(7));
        int first = mockingDetails(libraryClient).getInvocations().size();
        service.recommend(userId, new java.util.Random(7));
        assertThat(mockingDetails(libraryClient).getInvocations().size()).isEqualTo(first);
    }
}
