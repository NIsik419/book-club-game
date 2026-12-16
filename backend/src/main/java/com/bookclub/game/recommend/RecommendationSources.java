package com.bookclub.game.recommend;

import com.bookclub.game.book.client.BookApiException;
import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.book.client.BookSearchClient;
import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import com.bookclub.game.genre.KdcGenreMapper;
import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * 추천이 쓰는 바깥 호출(정보나루·카카오)을 전용 executor 에서 비동기로 부르고 캐시한다.
 * <ul>
 *   <li>캐시 키는 KDC·장르 코드·ISBN 뿐이다. 유저 정보는 절대 넣지 않는다 (전 유저 공용).</li>
 *   <li>같은 키를 동시에 부르면 한 번만 나간다. 실패(예외)는 캐시에 남지 않는다.</li>
 *   <li>부른 쪽이 기다리다 포기해도 호출은 계속돼서, 늦게 온 결과는 다음 요청이 쓴다.</li>
 * </ul>
 */
@Component
class RecommendationSources {

    private static final int POOL_PAGES = 3;
    private static final int POOL_PAGE_SIZE = 100;

    private final LibraryClient libraryClient;
    private final BookSearchClient bookClient;
    private final ExecutorService executor;
    private final boolean warmUp;
    private final Clock clock = Clock.systemDefaultZone();

    private final AsyncCache<String, List<LibraryBook>> recent = cache(Duration.ofHours(6), 50);
    private final AsyncCache<String, List<LibraryBook>> pool = cache(Duration.ofHours(6), 50);
    private final AsyncCache<String, List<LibraryBook>> mania = cache(Duration.ofHours(24), 2000);
    private final AsyncCache<String, List<BookInfo>> keyword = cache(Duration.ofHours(24), 50);
    private final AsyncCache<String, Optional<BookInfo>> lookup = cache(Duration.ofHours(24), 5000);

    RecommendationSources(LibraryClient libraryClient, BookSearchClient bookClient,
                          @Qualifier("recommendExecutor") ExecutorService recommendExecutor,
                          @Value("${recommend.warm-up:true}") boolean warmUp) {
        this.warmUp = warmUp;
        this.libraryClient = libraryClient;
        this.bookClient = bookClient;
        this.executor = recommendExecutor;
    }

    private static <V> AsyncCache<String, V> cache(Duration ttl, int maxSize) {
        return Caffeine.newBuilder().expireAfterWrite(ttl).maximumSize(maxSize).buildAsync();
    }

    /** 서버가 뜨면 전 유저 공용인 인기대출을 뒤에서 미리 받아 둔다 (첫 요청이 덜 기다리게) */
    @EventListener(ApplicationReadyEvent.class)
    void warmUp() {
        if (!warmUp) return;
        RecommendationService.POOL_KDCS.keySet().stream().map(KdcGenreMapper::popularKdcFor).distinct()
                .forEach(this::recentPopular);
        RecommendationService.POOL_KDCS.values().stream().flatMap(List::stream).distinct().forEach(this::genrePool);
    }

    /** 최근 30일 인기대출 30권 */
    CompletableFuture<List<LibraryBook>> recentPopular(String kdc) {
        return recent.get(kdc, (k, e) -> submit(() -> {
            LocalDate today = LocalDate.now(clock);
            return libraryClient.popularLoans(today.minusDays(30), today, k, 30);
        }));
    }

    /** 최근 1년 인기대출 1~300위. 세 쪽을 동시에 받고, 첫 쪽이 실패하면 전체 실패(캐시 안 함) */
    CompletableFuture<List<LibraryBook>> genrePool(String kdc) {
        return pool.get(kdc, (k, e) -> {
            LocalDate today = LocalDate.now(clock);
            List<CompletableFuture<List<LibraryBook>>> pages = IntStream.rangeClosed(1, POOL_PAGES)
                    .mapToObj(page -> submit(() ->
                            libraryClient.popularLoans(today.minusYears(1), today, k, page, POOL_PAGE_SIZE)))
                    .toList();
            return CompletableFuture.allOf(pages.toArray(CompletableFuture[]::new))
                    .handle((ignored, error) -> merge(pages));
        });
    }

    private static List<LibraryBook> merge(List<CompletableFuture<List<LibraryBook>>> pages) {
        List<LibraryBook> all = new ArrayList<>();
        for (int page = 0; page < pages.size(); page++) {
            if (page > 0 && pages.get(page).isCompletedExceptionally()) break;
            List<LibraryBook> got = pages.get(page).join();
            // ranking 이 안 오면 순서로 채움
            for (int i = 0; i < got.size(); i++) {
                LibraryBook b = got.get(i);
                int rank = b.ranking() != null ? b.ranking() : page * POOL_PAGE_SIZE + i + 1;
                all.add(new LibraryBook(b.isbn13(), b.title(), b.author(), b.publisher(), b.publicationYear(),
                        b.kdcNo(), b.kdcName(), b.loanCount(), rank));
            }
            if (got.size() < POOL_PAGE_SIZE) break;
        }
        return all;
    }

    /** 마니아 추천. 키는 기준이 된 책 ISBN 묶음 */
    CompletableFuture<List<LibraryBook>> mania(List<String> seedIsbns) {
        return mania.get(String.join(";", seedIsbns), (k, e) -> submit(() ->
                libraryClient.recommendations(seedIsbns, LibraryClient.RecommendType.MANIA)));
    }

    CompletableFuture<List<BookInfo>> keyword(String searchKeyword) {
        return keyword.get(searchKeyword, (k, e) -> submit(() -> bookClient.searchByKeyword(k)));
    }

    CompletableFuture<Optional<BookInfo>> lookup(String isbn13) {
        return lookup.get(isbn13, (k, e) -> submit(() -> bookClient.lookup(k)));
    }

    /** 검색 결과로 이미 받은 책은 ISBN 조회를 또 하지 않는다 */
    void remember(BookInfo book) {
        lookup.asMap().putIfAbsent(book.isbn13(), CompletableFuture.completedFuture(Optional.of(book)));
    }

    private <T> CompletableFuture<T> submit(Supplier<T> call) {
        try {
            return CompletableFuture.supplyAsync(call, executor);
        } catch (RejectedExecutionException e) {
            return CompletableFuture.failedFuture(new BookApiException("추천 조회가 밀려서 건너뜀"));
        }
    }

    void clear() {
        recent.synchronous().invalidateAll();
        pool.synchronous().invalidateAll();
        mania.synchronous().invalidateAll();
        keyword.synchronous().invalidateAll();
        lookup.synchronous().invalidateAll();
    }
}
