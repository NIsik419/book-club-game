package com.bookclub.game.recommend;

import com.bookclub.game.book.client.BookSearchClient;
import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.db.ExpectedPopularCalls;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** 추천이 부르는 인기대출 호출이 바뀌면 여기가 깨진다 → LibraryImporter 도 같이 고칠 것 */
class RecommendationSourcesCallsTest {

    @Test
    void 추천이_부르는_인기대출_호출() throws Exception {
        Set<String> calls = ConcurrentHashMap.newKeySet();
        LibraryClient recording = new LibraryClient() {
            public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageSize) {
                return popularLoans(from, to, kdc, 1, pageSize);
            }

            public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageNo, int pageSize) {
                calls.add(ExpectedPopularCalls.describe(from, to, kdc, pageNo, pageSize));
                return List.of();
            }

            public List<LibraryBook> recommendations(List<String> isbn13s, RecommendType type) {
                return List.of();
            }

            public Optional<LibraryDetail> detail(String isbn13) {
                return Optional.empty();
            }

            public List<LibraryKeyword> keywords(String isbn13) {
                return List.of();
            }
        };
        ExecutorService executor = Executors.newFixedThreadPool(4);
        new RecommendationSources(recording, mock(BookSearchClient.class), executor, true).warmUp();
        executor.shutdown();
        assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();

        assertThat(calls).isEqualTo(ExpectedPopularCalls.ALL);
    }
}
