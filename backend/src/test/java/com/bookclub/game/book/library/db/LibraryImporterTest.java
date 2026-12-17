package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.LibraryClient.*;
import com.bookclub.game.book.client.BookApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

/** 가져오기 작업을 실제 최소 컨텍스트 + H2 로 돌린다. 정보나루는 가짜 */
class LibraryImporterTest {

    ConfigurableApplicationContext ctx;
    JdbcTemplate jdbc;
    PopularLoanRepository popular;
    RecommendedRepository recommended;
    DetailRepository details;
    KeywordRepository keywords;
    CallCountRepository callCounts;
    TransactionTemplate tx;
    FakeSource source = new FakeSource();
    Clock clock = Clock.fixed(Instant.parse("2026-12-18T01:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        ctx = LibraryImportApplication.start(
                "--spring.datasource.url=jdbc:h2:mem:import-" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
                "--spring.datasource.username=sa", "--spring.datasource.password=",
                "--spring.jpa.hibernate.ddl-auto=create");
        jdbc = ctx.getBean(JdbcTemplate.class);
        popular = ctx.getBean(PopularLoanRepository.class);
        recommended = ctx.getBean(RecommendedRepository.class);
        details = ctx.getBean(DetailRepository.class);
        keywords = ctx.getBean(KeywordRepository.class);
        callCounts = ctx.getBean(CallCountRepository.class);
        tx = new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class));
        // 게임 서버가 만들어 두는 테이블 중 가져오기가 읽는 칸만
        jdbc.execute("create table book (id bigint primary key, isbn13 varchar(13))");
        jdbc.execute("create table user_book (book_id bigint, status varchar(20), rating int)");
    }

    @AfterEach
    void tearDown() {
        ctx.close();
    }

    @Test
    void 추천이_쓰는_인기대출을_전부_받아_저장한다() {
        LibraryImporter.Summary summary = run(450);

        assertThat(source.popularCalls).containsExactlyInAnyOrderElementsOf(ExpectedPopularCalls.ALL);
        assertThat(summary.clean()).isTrue();
        assertThat(summary.succeeded()).isEqualTo(23);
        assertThat(popular.count()).isEqualTo(5 * 30 + 6 * 300);
    }

    @Test
    void 일부_쪽이_실패하면_그_묶음은_예전_데이터가_남고_나머지는_갈린다() {
        popular.save(oldRow("year", "8"));
        popular.save(oldRow("year", "9"));
        source.failWhen = c -> c.equals("1년 kdc=8 page=3 size=100");

        LibraryImporter.Summary summary = run(450);

        assertThat(titles("year", "8", 1)).containsExactly("예전 책");
        assertThat(titles("year", "8", 2)).isEmpty();
        assertThat(titles("year", "9", 1)).hasSize(100).doesNotContain("예전 책");
        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.clean()).isFalse();
        assertThat(summary.text()).contains("성공 22 / 실패 1").contains("year kdc=8 3쪽 실패");
    }

    @Test
    void 첫_쪽이_0권이면_예전_데이터를_지우지_않는다() {
        popular.save(oldRow("recent30", "8"));
        source.emptyWhen = c -> c.equals("30일 kdc=8 page=1 size=30");

        LibraryImporter.Summary summary = run(450);

        assertThat(titles("recent30", "8", 1)).containsExactly("예전 책");
        assertThat(summary.problems()).anyMatch(p -> p.contains("0권"));
    }

    @Test
    void 저장_도중_실패하면_삭제도_되돌아간다() {
        popular.save(oldRow("recent30", "3"));
        jdbc.execute("alter table library_popular_loan add constraint no_new check (kdc <> '3' or title = '예전 책')");

        LibraryImporter.Summary summary = run(450);

        assertThat(titles("recent30", "3", 1)).containsExactly("예전 책");
        assertThat(summary.problems()).anyMatch(p -> p.contains("recent30 kdc=3 저장 실패"));
    }

    @Test
    void 마니아는_4점_이상_읽은_책만_부르고_실패하면_예전_추천이_남는다() {
        shelf(1, "9791111111111", "READ", 5);
        shelf(2, "9792222222222", "READ", 4);
        shelf(3, "9793333333333", "READ", 3);
        shelf(4, "9794444444444", "WANT_TO_READ", null);
        recommended.save(new RecommendedRow("9792222222222", RecommendType.MANIA, 0, book("9798888888888", "예전 추천"),
                Instant.parse("2026-12-01T00:00:00Z")));
        source.failWhen = c -> c.equals("mania 9792222222222");

        run(450);

        // 한 번도 못 받은 책이 먼저
        assertThat(source.maniaCalls).containsExactly("9791111111111", "9792222222222");
        assertThat(recommended.findAll()).extracting(r -> r.getSeedIsbn13() + " " + r.getBook().toBook().title())
                .containsExactlyInAnyOrder("9792222222222 예전 추천", "9791111111111 추천 9791111111111");
    }

    @Test
    void 상세와_키워드는_서재의_모든_책에서_없는_것만_부른다() {
        shelf(1, "9791111111111", "READ", 2);
        shelf(2, "9792222222222", "WANT_TO_READ", null);
        details.save(new DetailRow("9791111111111", new LibraryDetail("9791111111111", "813", "소설", "있음"), clock.instant()));
        keywords.save(new KeywordRow("9791111111111", new LibraryKeyword("바다", 1), clock.instant()));

        run(450);

        assertThat(source.detailCalls).containsExactly("9792222222222");
        assertThat(source.keywordCalls).containsExactly("9792222222222");
        assertThat(details.count()).isEqualTo(2);
        assertThat(keywords.existsByIsbn13("9792222222222")).isTrue();
    }

    @Test
    void 상한에_닿으면_멈추고_반만_받은_묶음은_저장하지_않는다() {
        popular.save(oldRow("year", "1"));

        // 최근 30일 5회 + 1년 kdc=1 의 1·2쪽에서 상한
        LibraryImporter.Summary summary = run(7);

        assertThat(source.total()).isEqualTo(7);
        assertThat(summary.stopped()).contains("상한 7회");
        assertThat(titles("year", "1", 1)).containsExactly("예전 책");
        assertThat(titles("year", "1", 2)).isEmpty();
    }

    @Test
    void 상한은_하루_단위라_같은_날_다시_돌려도_더_안_부르고_다음_날은_부른다() {
        run(7);
        run(7);
        assertThat(source.total()).isEqualTo(7);

        clock = Clock.offset(clock, Duration.ofDays(1));
        run(7);
        assertThat(source.total()).isEqualTo(14);
    }

    @Test
    void 실패한_호출도_횟수에_들어간다() {
        source.failWhen = c -> c.equals("30일 kdc=3 page=1 size=30");
        run(3);
        assertThat(source.total()).isEqualTo(3);
        assertThat(callCounts.findAll()).singleElement().extracting(CallCountRow::getCalls).isEqualTo(3);
    }

    @Test
    void 상한은_설정으로도_500을_못_넘긴다() {
        callCounts.save(countOf(500));
        LibraryImporter.Summary summary = run(10_000);
        assertThat(source.total()).isZero();
        assertThat(summary.stopped()).contains("상한 500회");
    }

    @Test
    void 연속으로_계속_실패하면_멈춘다() {
        source.failWhen = c -> true;
        LibraryImporter.Summary summary = run(450);
        assertThat(source.total()).isEqualTo(LibraryImporter.MAX_CONSECUTIVE_FAILURES);
        assertThat(summary.stopped()).contains("연속 실패");
    }

    // ---- 도우미 ----

    LibraryImporter.Summary run(int maxCalls) {
        return new LibraryImporter(source, popular, recommended, details, keywords, callCounts, tx, jdbc, clock,
                maxCalls, Duration.ZERO).run();
    }

    CallCountRow countOf(int n) {
        CallCountRow row = new CallCountRow(LocalDate.of(2026, 12, 18));
        for (int i = 0; i < n; i++) row.increment(clock.instant());
        return row;
    }

    PopularLoanRow oldRow(String period, String kdc) {
        return new PopularLoanRow(period, kdc, 1, 0, book("9790000000000", "예전 책"), Instant.parse("2026-12-01T00:00:00Z"));
    }

    List<String> titles(String period, String kdc, int page) {
        return popular.findByPeriodAndKdcAndPageNoOrderBySeq(period, kdc, page).stream()
                .map(r -> r.getBook().toBook().title()).toList();
    }

    void shelf(long id, String isbn, String status, Integer rating) {
        jdbc.update("insert into book values (?, ?)", id, isbn);
        jdbc.update("insert into user_book values (?, ?, ?)", id, status, rating);
    }

    static LibraryBook book(String isbn, String title) {
        return new LibraryBook(isbn, title, "저자", "출판사", "2025", "813", "소설", 10, 1);
    }

    static class FakeSource implements LibraryClient {
        List<String> popularCalls = new ArrayList<>(), maniaCalls = new ArrayList<>(),
                detailCalls = new ArrayList<>(), keywordCalls = new ArrayList<>();
        Predicate<String> failWhen = c -> false;
        Predicate<String> emptyWhen = c -> false;

        int total() {
            return popularCalls.size() + maniaCalls.size() + detailCalls.size() + keywordCalls.size();
        }

        void maybeFail(String call) {
            if (failWhen.test(call)) throw new BookApiException("시간 초과");
        }

        public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageSize) {
            return popularLoans(from, to, kdc, 1, pageSize);
        }

        @Override
        public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageNo, int pageSize) {
            String call = ExpectedPopularCalls.describe(from, to, kdc, pageNo, pageSize);
            popularCalls.add(call);
            maybeFail(call);
            if (emptyWhen.test(call)) return List.of();
            return Collections.nCopies(pageSize, book("9795555555555", "새 책"));
        }

        public List<LibraryBook> recommendations(List<String> isbn13s, RecommendType type) {
            String seed = String.join(";", isbn13s);
            maniaCalls.add(seed);
            maybeFail("mania " + seed);
            return List.of(book("9796666666666", "추천 " + seed));
        }

        public Optional<LibraryDetail> detail(String isbn13) {
            detailCalls.add(isbn13);
            maybeFail("detail " + isbn13);
            return Optional.of(new LibraryDetail(isbn13, "813", "소설", "소개"));
        }

        public List<LibraryKeyword> keywords(String isbn13) {
            keywordCalls.add(isbn13);
            maybeFail("keywords " + isbn13);
            return List.of(new LibraryKeyword("밤", 2.0));
        }
    }
}
