package com.bookclub.game.book;

import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.heroine.HeroineDtos.UnlockedHeroineResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class BookDtos {

    private BookDtos() {
    }

    /** 검색 결과 한 권 + 우리 게임 장르로 어디에 들어가는지 */
    public record BookSearchItem(
            String isbn13, String title, String author, String publisher, String coverUrl,
            String categoryName, String genreCode, String genreName, boolean alreadyRead
    ) {
        public static BookSearchItem of(BookInfo b, String genreCode, String genreName, boolean alreadyRead) {
            return new BookSearchItem(b.isbn13(), b.title(), b.author(), b.publisher(), b.cover(),
                    b.categoryName(), genreCode, genreName, alreadyRead);
        }
    }

    /** 책 검색 페이지 응답 */
    public record BookSearchResponse(List<BookSearchItem> items, int page, boolean isEnd) {
    }

    public record RegisterBookRequest(
            @NotBlank String isbn13,
            @NotNull @Min(1) @Max(5) Integer rating,
            @Size(max = 100) String review
    ) {
    }

    public record WantToReadRequest(@NotBlank String isbn13, String recommendedBy) {
    }

    /** 책 등록 결과: 점수 애니메이션 + (문턱 넘었으면) 해금 이벤트와 첫 만남 스토리 */
    public record RegisterBookResponse(
            UserBookResponse userBook,
            String genreCode,
            String genreName,
            int pointsAdded,
            int scoreBefore,
            int scoreAfter,
            int threshold,
            List<UnlockedHeroineResponse> unlockedHeroines
    ) {
    }

    public record UserBookResponse(
            Long id, String isbn13, String title, String author, String publisher, String coverUrl,
            String genreCode, String genreName, String status, Integer rating, String review,
            int pointsEarned, LocalDateTime readAt, String recommendedBy, String description
    ) {
        public static UserBookResponse from(UserBook ub) {
            Book b = ub.getBook();
            return new UserBookResponse(ub.getId(), b.getIsbn13(), b.getTitle(), b.getAuthor(), b.getPublisher(),
                    b.getCoverUrl(),
                    b.getGenre() == null ? null : b.getGenre().getCode(),
                    b.getGenre() == null ? null : b.getGenre().getName(),
                    ub.getStatus().name(), ub.getRating(), ub.getReview(), ub.getPointsEarned(), ub.getReadAt(),
                    ub.getRecommendedBy(), b.getDescription());
        }
    }
}
