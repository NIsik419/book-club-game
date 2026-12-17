package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import com.bookclub.game.book.library.LibraryClient.LibraryDetail;
import com.bookclub.game.book.library.LibraryClient.LibraryKeyword;
import com.bookclub.game.book.library.LibraryClient.RecommendType;
import com.bookclub.game.genre.KdcGenreMapper;
import com.bookclub.game.recommend.RecommendationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Supplier;

/**
 * 정보나루를 불러 {@link DbLibraryClient} 가 읽는 테이블을 채운다.
 * <ul>
 *   <li>순서: 인기대출 → 아직 없는 상세·키워드 → 마니아 추천 (오래된 것부터). 상한에 걸리면 뒤의 것이 다음 주로 밀린다.</li>
 *   <li>인기대출은 (기간, KDC) 묶음의 쪽을 전부 받은 뒤에만, 마니아 추천은 기준 책 단위로 받은 뒤에만 트랜잭션으로 교체.</li>
 *   <li>호출은 부르기 전에 DB 에 센다. 실패한 호출도 1회.</li>
 * </ul>
 */
@Slf4j
class LibraryImporter {

    static final String RECENT = "recent30";
    static final String YEAR = "year";
    // RecommendationSources 가 부르는 것과 같은 값 (LibraryImportPlanTest 가 확인)
    static final int RECENT_SIZE = 30;
    static final int YEAR_PAGES = 3;
    static final int YEAR_PAGE_SIZE = 100;
    static final int MAX_CONSECUTIVE_FAILURES = 10;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final LibraryClient source;
    private final PopularLoanRepository popular;
    private final RecommendedRepository recommended;
    private final DetailRepository details;
    private final KeywordRepository keywords;
    private final CallCountRepository callCounts;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final int maxCalls;
    private final Duration interval;

    private int succeeded, failed, popularBooks, maniaBooks, detailBooks, keywordRows, consecutiveFailures;
    private final List<String> problems = new ArrayList<>();

    LibraryImporter(LibraryClient source, PopularLoanRepository popular, RecommendedRepository recommended,
                    DetailRepository details, KeywordRepository keywords, CallCountRepository callCounts,
                    TransactionTemplate tx, JdbcTemplate jdbc, Clock clock, int maxCalls, Duration interval) {
        this.source = source;
        this.popular = popular;
        this.recommended = recommended;
        this.details = details;
        this.keywords = keywords;
        this.callCounts = callCounts;
        this.tx = tx;
        this.jdbc = jdbc;
        this.clock = clock;
        this.maxCalls = Math.max(0, Math.min(500, maxCalls)); // 설정으로도 하루 500 을 못 넘긴다
        this.interval = interval;
    }

    record Summary(int succeeded, int failed, int popularBooks, int maniaBooks, int detailBooks, int keywordRows,
                   String stopped, List<String> problems) {
        boolean clean() {
            return failed == 0 && stopped == null && problems.isEmpty();
        }

        String text() {
            StringBuilder sb = new StringBuilder("\n===== 정보나루 가져오기 요약 =====\n");
            sb.append("호출: 성공 ").append(succeeded).append(" / 실패 ").append(failed).append("\n");
            sb.append("저장: 인기대출 ").append(popularBooks).append("권, 마니아 추천 ").append(maniaBooks)
                    .append("권, 상세 ").append(detailBooks).append("권, 키워드 ").append(keywordRows).append("개\n");
            if (stopped != null) sb.append("중간에 멈춤: ").append(stopped).append("\n");
            problems.forEach(p -> sb.append("- ").append(p).append("\n"));
            return sb.toString();
        }
    }

    /** 더 부르면 안 됨 (상한 또는 연속 실패) */
    private static final class Stop extends RuntimeException {
        Stop(String message) {
            super(message, null, false, false);
        }
    }

    /** 이번 호출 하나만 실패. 메시지는 이미 problems 에 있음 */
    private static final class CallFailed extends RuntimeException {
        CallFailed() {
            super(null, null, false, false);
        }
    }

    Summary run() {
        String stopped = null;
        try {
            for (String kdc : recentKdcs()) popularGroup(RECENT, kdc);
            for (String kdc : yearKdcs()) popularGroup(YEAR, kdc);
            for (String isbn : userIsbns()) bookInfo(isbn);
            for (String isbn : maniaSeeds()) mania(isbn);
        } catch (Stop e) {
            stopped = e.getMessage();
            log.warn("정보나루 가져오기 중단: {}", stopped);
        }
        return new Summary(succeeded, failed, popularBooks, maniaBooks, detailBooks, keywordRows, stopped,
                List.copyOf(problems));
    }

    static List<String> recentKdcs() {
        return RecommendationService.POOL_KDCS.keySet().stream()
                .map(KdcGenreMapper::popularKdcFor).filter(Objects::nonNull).distinct().sorted().toList();
    }

    static List<String> yearKdcs() {
        return RecommendationService.POOL_KDCS.values().stream().flatMap(List::stream).distinct().sorted().toList();
    }

    private void popularGroup(String period, String kdc) {
        LocalDate today = LocalDate.now(clock.withZone(KST));
        boolean recent = period.equals(RECENT);
        LocalDate from = recent ? today.minusDays(30) : today.minusYears(1);
        int pages = recent ? 1 : YEAR_PAGES;
        int size = recent ? RECENT_SIZE : YEAR_PAGE_SIZE;
        String label = "인기대출 " + period + " kdc=" + kdc;

        List<PopularLoanRow> rows = new ArrayList<>();
        Instant now = clock.instant();
        for (int page = 1; page <= pages; page++) {
            int p = page;
            List<LibraryBook> got;
            try {
                got = call(label + " " + p + "쪽", () -> source.popularLoans(from, today, kdc, p, size));
            } catch (CallFailed e) {
                return; // 한 쪽이라도 못 받았으면 이 묶음은 예전 데이터 그대로
            }
            if (p == 1 && got.isEmpty()) {
                problems.add(label + ": 0권이 와서 예전 데이터를 그대로 둠");
                return;
            }
            for (int i = 0; i < got.size(); i++) rows.add(new PopularLoanRow(period, kdc, p, i, got.get(i), now));
            if (got.size() < size) break;
        }
        if (save(label, () -> {
            popular.deleteGroup(period, kdc);
            popular.saveAll(rows);
        })) popularBooks += rows.size();
    }

    private void bookInfo(String isbn) {
        if (!details.existsById(isbn)) {
            try {
                Optional<LibraryDetail> got = call("상세 " + isbn, () -> source.detail(isbn));
                got.ifPresent(d -> {
                    if (save("상세 " + isbn, () -> details.save(new DetailRow(isbn, d, clock.instant())))) detailBooks++;
                });
            } catch (CallFailed e) {
                // 다음 실행 때 다시
            }
        }
        if (!keywords.existsByIsbn13(isbn)) {
            try {
                List<LibraryKeyword> got = call("키워드 " + isbn, () -> source.keywords(isbn));
                Instant now = clock.instant();
                List<KeywordRow> rows = got.stream()
                        .filter(k -> k.word() != null && !k.word().isBlank())
                        .map(k -> new KeywordRow(isbn, k, now))
                        .toList();
                if (!rows.isEmpty() && save("키워드 " + isbn, () -> keywords.saveAll(rows))) keywordRows += rows.size();
            } catch (CallFailed e) {
                // 다음 실행 때 다시
            }
        }
    }

    private void mania(String seed) {
        List<LibraryBook> got;
        try {
            got = call("마니아 " + seed, () -> source.recommendations(List.of(seed), RecommendType.MANIA));
        } catch (CallFailed e) {
            return;
        }
        if (got.isEmpty()) return; // 예전에 받은 게 있으면 그대로 둠
        Instant now = clock.instant();
        List<RecommendedRow> rows = new ArrayList<>();
        for (int i = 0; i < got.size(); i++) rows.add(new RecommendedRow(seed, RecommendType.MANIA, i, got.get(i), now));
        if (save("마니아 " + seed, () -> {
            recommended.deleteSeed(seed, RecommendType.MANIA);
            recommended.saveAll(rows);
        })) maniaBooks += rows.size();
    }

    /** 서재에 있는 책 전부 (읽은 책 + 읽을 책) */
    private List<String> userIsbns() {
        return jdbc.queryForList("""
                select distinct b.isbn13 from user_book ub join book b on b.id = ub.book_id
                order by b.isbn13""", String.class);
    }

    /** 누구든 4점 이상 준 책. 한 번도 못 받은 것 먼저, 그다음 받은 지 오래된 것부터 */
    private List<String> maniaSeeds() {
        return jdbc.queryForList("""
                select s.isbn13 from (
                    select distinct b.isbn13 as isbn13 from user_book ub join book b on b.id = ub.book_id
                    where ub.status = 'READ' and ub.rating >= 4) s
                left join (
                    select seed_isbn13, max(imported_at) as last_at from library_recommendation
                    where type = 'MANIA' group by seed_isbn13) r on r.seed_isbn13 = s.isbn13
                order by r.last_at asc nulls first, s.isbn13""", String.class);
    }

    private <T> T call(String label, Supplier<T> request) {
        reserve();
        try {
            T result = request.get();
            succeeded++;
            consecutiveFailures = 0;
            return result;
        } catch (RuntimeException e) {
            failed++;
            // HttpLibraryClient 의 예외 메시지에는 URL·키가 없다
            problems.add(label + " 실패: " + e.getMessage());
            if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                throw new Stop(MAX_CONSECUTIVE_FAILURES + "번 연속 실패 (네트워크나 키 확인)");
            }
            throw new CallFailed();
        }
    }

    private void reserve() {
        LocalDate today = LocalDate.now(clock.withZone(KST));
        boolean first = succeeded + failed == 0;
        Boolean ok = tx.execute(status -> {
            CallCountRow row = callCounts.findById(today).orElseGet(() -> new CallCountRow(today));
            if (row.getCalls() >= maxCalls) return false;
            row.increment(clock.instant());
            callCounts.save(row);
            return true;
        });
        if (!Boolean.TRUE.equals(ok)) throw new Stop("오늘 호출 상한 " + maxCalls + "회 도달");
        if (!first && !interval.isZero()) {
            try {
                Thread.sleep(interval.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new Stop("작업이 취소됨");
            }
        }
    }

    private boolean save(String label, Runnable write) {
        try {
            tx.executeWithoutResult(status -> write.run());
            return true;
        } catch (RuntimeException e) {
            log.warn("{} 저장 실패: {}", label, e.getClass().getSimpleName());
            problems.add(label + " 저장 실패: " + e.getClass().getSimpleName());
            return false;
        }
    }
}
