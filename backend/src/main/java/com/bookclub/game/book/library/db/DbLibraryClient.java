package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Supplier;

/**
 * 미리 받아 둔 정보나루 데이터를 DB 에서 읽는 클라이언트. library.provider=db 일 때 등록.
 * 채우는 쪽은 {@link LibraryImporter} (한국 PC 에서 주 1회, docs/deploy.md).
 * 없는 데이터와 DB 오류는 빈 값으로 돌려서, 부르는 쪽의 카카오·키워드 fallback 이 그대로 돈다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "library.provider", havingValue = "db")
@RequiredArgsConstructor
class DbLibraryClient implements LibraryClient {

    private final PopularLoanRepository popular;
    private final RecommendedRepository recommended;
    private final DetailRepository details;
    private final KeywordRepository keywords;

    @Override
    public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageSize) {
        return popularLoans(from, to, kdc, 1, pageSize);
    }

    /** 날짜는 정확히 맞추지 않는다: 기간 길이로 최근 30일 / 1년 중 어느 묶음인지만 고름 */
    @Override
    public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageNo, int pageSize) {
        if (kdc == null) return List.of();
        String period = ChronoUnit.DAYS.between(from, to) <= 60 ? LibraryImporter.RECENT : LibraryImporter.YEAR;
        return read("인기대출", List.of(), () -> popular
                .findByPeriodAndKdcAndPageNoOrderBySeq(period, kdc, Math.max(1, pageNo)).stream()
                .limit(Math.max(0, pageSize))
                .map(r -> r.getBook().toBook())
                .toList());
    }

    /** 기준 책마다 따로 저장돼 있어서, 여러 권이면 한 권씩 번갈아 섞고 중복과 기준 책 자신은 뺀다 */
    @Override
    public List<LibraryBook> recommendations(List<String> isbn13s, RecommendType type) {
        if (isbn13s == null || isbn13s.isEmpty()) return List.of();
        return read("추천도서", List.of(), () -> {
            List<RecommendedRow> rows = new ArrayList<>(recommended.findBySeedIsbn13InAndTypeOrderBySeq(isbn13s, type));
            rows.sort(Comparator.comparingInt(RecommendedRow::getSeq)
                    .thenComparingInt(r -> isbn13s.indexOf(r.getSeedIsbn13())));
            Map<String, LibraryBook> merged = new LinkedHashMap<>();
            for (RecommendedRow r : rows) {
                LibraryBook b = r.getBook().toBook();
                if (!isbn13s.contains(b.isbn13())) merged.putIfAbsent(b.isbn13(), b);
            }
            return List.copyOf(merged.values());
        });
    }

    @Override
    public Optional<LibraryDetail> detail(String isbn13) {
        if (isbn13 == null) return Optional.empty();
        return read("도서 상세", Optional.empty(), () -> details.findById(isbn13).map(DetailRow::toDetail));
    }

    @Override
    public List<LibraryKeyword> keywords(String isbn13) {
        if (isbn13 == null) return List.of();
        return read("키워드", List.of(), () -> keywords.findByIsbn13OrderByWeightDescIdAsc(isbn13).stream()
                .map(k -> new LibraryKeyword(k.getWord(), k.getWeight()))
                .toList());
    }

    private static <T> T read(String what, T fallback, Supplier<T> query) {
        try {
            return query.get();
        } catch (RuntimeException e) {
            log.warn("정보나루 DB 읽기 실패({}): {} → 카카오 검색/키워드 판별로 대신함", what, e.getClass().getSimpleName());
            return fallback;
        }
    }
}
