package com.bookclub.game.book.library.db;

import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.LibraryClient.*;
import com.bookclub.game.genre.BookGenreResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** library.provider=db: 테이블에서 읽기, 비어 있을 때 기존 카카오·키워드 fallback */
@SpringBootTest(properties = {"library.provider=db", "library.api-key=", "book.provider=stub", "llm.provider=stub"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DbLibraryClientTest {

    static final Instant NOW = Instant.parse("2026-12-18T01:00:00Z");
    static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

    @Autowired
    LibraryClient client;
    @Autowired
    PopularLoanRepository popular;
    @Autowired
    RecommendedRepository recommended;
    @Autowired
    DetailRepository details;
    @Autowired
    KeywordRepository keywords;
    @Autowired
    BookGenreResolver genreResolver;
    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;

    @BeforeEach
    @AfterEach
    void clear() {
        popular.deleteAll();
        recommended.deleteAll();
        details.deleteAll();
        keywords.deleteAll();
    }

    @Test
    void provider_db_면_DB_클라이언트가_등록된다() {
        assertThat(client).isInstanceOf(DbLibraryClient.class);
    }

    @Test
    void 인기대출은_기간_kdc_쪽으로_골라_받은_순서대로() {
        popular.saveAll(List.of(
                new PopularLoanRow("recent30", "8", 1, 1, book("2", "요즘 둘째"), NOW),
                new PopularLoanRow("recent30", "8", 1, 0, book("1", "요즘 첫째"), NOW),
                new PopularLoanRow("recent30", "4", 1, 0, book("3", "요즘 과학"), NOW),
                new PopularLoanRow("year", "8", 1, 0, book("4", "1년 1쪽"), NOW),
                new PopularLoanRow("year", "8", 2, 0, book("5", "1년 2쪽"), NOW)));

        assertThat(client.popularLoans(TODAY.minusDays(30), TODAY, "8", 30))
                .extracting(LibraryBook::title).containsExactly("요즘 첫째", "요즘 둘째");
        assertThat(client.popularLoans(TODAY.minusDays(30), TODAY, "8", 1))
                .extracting(LibraryBook::title).containsExactly("요즘 첫째");
        assertThat(client.popularLoans(TODAY.minusYears(1), TODAY, "8", 1, 100))
                .extracting(LibraryBook::title).containsExactly("1년 1쪽");
        assertThat(client.popularLoans(TODAY.minusYears(1), TODAY, "8", 2, 100))
                .extracting(LibraryBook::title).containsExactly("1년 2쪽");
    }

    @Test
    void 저장한_책_필드가_그대로_돌아온다() {
        LibraryBook b = new LibraryBook("9791234567890", "제목", "저자", "출판사", "2024", "813.7", "한국소설", 42, 7);
        popular.save(new PopularLoanRow("recent30", "8", 1, 0, b, NOW));

        assertThat(client.popularLoans(TODAY.minusDays(30), TODAY, "8", 30)).containsExactly(b);
    }

    @Test
    void 추천은_기준_책들을_번갈아_섞고_중복과_기준_책은_뺀다() {
        recommended.saveAll(List.of(
                new RecommendedRow("A", RecommendType.MANIA, 0, book("x", "x"), NOW),
                new RecommendedRow("A", RecommendType.MANIA, 1, book("y", "y"), NOW),
                new RecommendedRow("B", RecommendType.MANIA, 0, book("z", "z"), NOW),
                new RecommendedRow("B", RecommendType.MANIA, 1, book("x", "x"), NOW),
                new RecommendedRow("B", RecommendType.MANIA, 2, book("A", "기준 책"), NOW),
                new RecommendedRow("C", RecommendType.MANIA, 0, book("w", "남의 것"), NOW)));

        assertThat(client.recommendations(List.of("A", "B"), RecommendType.MANIA))
                .extracting(LibraryBook::isbn13).containsExactly("x", "z", "y");
        assertThat(client.recommendations(List.of("A"), RecommendType.READER)).isEmpty();
    }

    @Test
    void 상세와_키워드() {
        LibraryDetail d = new LibraryDetail("9791234567890", "843", "영미소설", "밀실에서 벌어진 살인");
        details.save(new DetailRow(d.isbn13(), d, NOW));
        keywords.saveAll(List.of(
                new KeywordRow(d.isbn13(), new LibraryKeyword("저택", 0.5), NOW),
                new KeywordRow(d.isbn13(), new LibraryKeyword("탐정", 2.5), NOW)));

        assertThat(client.detail(d.isbn13())).contains(d);
        assertThat(client.keywords(d.isbn13())).extracting(LibraryKeyword::word).containsExactly("탐정", "저택");
    }

    @Test
    void 데이터가_없으면_빈_값() {
        assertThat(client.popularLoans(TODAY.minusDays(30), TODAY, "8", 30)).isEmpty();
        assertThat(client.popularLoans(TODAY.minusDays(30), TODAY, null, 30)).isEmpty();
        assertThat(client.popularLoans(TODAY.minusYears(1), TODAY, "8", 3, 100)).isEmpty();
        assertThat(client.recommendations(List.of("9791234567890"), RecommendType.MANIA)).isEmpty();
        assertThat(client.detail("9791234567890")).isEmpty();
        assertThat(client.keywords("9791234567890")).isEmpty();
    }

    @Test
    void DB_오류도_예외_대신_빈_값() {
        PopularLoanRepository p = mock(PopularLoanRepository.class);
        RecommendedRepository r = mock(RecommendedRepository.class);
        DetailRepository d = mock(DetailRepository.class);
        KeywordRepository k = mock(KeywordRepository.class);
        DataAccessResourceFailureException down = new DataAccessResourceFailureException("down");
        when(p.findByPeriodAndKdcAndPageNoOrderBySeq(any(), any(), anyInt())).thenThrow(down);
        when(r.findBySeedIsbn13InAndTypeOrderBySeq(any(), any())).thenThrow(down);
        when(d.findById(anyString())).thenThrow(down);
        when(k.findByIsbn13OrderByWeightDescIdAsc(anyString())).thenThrow(down);
        DbLibraryClient broken = new DbLibraryClient(p, r, d, k);

        assertThat(broken.popularLoans(TODAY.minusDays(30), TODAY, "8", 30)).isEmpty();
        assertThat(broken.recommendations(List.of("1"), RecommendType.MANIA)).isEmpty();
        assertThat(broken.detail("1")).isEmpty();
        assertThat(broken.keywords("1")).isEmpty();
    }

    @Test
    void 테이블이_비어_있어도_추천은_카카오_검색으로_나온다() throws Exception {
        String body = """
                {"email":"%s@test.com","password":"password123","nickname":"신입"}
                """.formatted(UUID.randomUUID());
        String json = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String token = om.readTree(json).findValue("token") != null ? om.readTree(json).findValue("token").asText()
                : om.readTree(json).findValue("accessToken").asText();

        mvc.perform(get("/api/recommendations").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.books").isNotEmpty());
    }

    @Test
    void 상세_키워드가_없으면_장르는_키워드_판별로_DB에_있으면_KDC로() {
        BookInfo info = new BookInfo("9791234567890", "살인 사건의 탐정", "저자", "출판사", null, null, null,
                "명탐정이 추적하는 추리 미스터리");
        assertThat(genreResolver.resolveFull(info)).get().extracting(g -> g.getCode()).isEqualTo("MYSTERY");

        details.save(new DetailRow(info.isbn13(), new LibraryDetail(info.isbn13(), "911", "한국사", ""), NOW));
        assertThat(genreResolver.resolveFull(info)).get().extracting(g -> g.getCode()).isEqualTo("HISTORY_ART");
    }

    static LibraryBook book(String isbn, String title) {
        return new LibraryBook(isbn, title, "저자", "출판사", "2025", "813", "소설", 10, 1);
    }
}
