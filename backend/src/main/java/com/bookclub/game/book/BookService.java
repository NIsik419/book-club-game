package com.bookclub.game.book;

import com.bookclub.game.book.BookDtos.*;
import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.book.client.BookSearchClient;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.genre.Genre;
import com.bookclub.game.genre.BookGenreResolver;
import com.bookclub.game.genre.GenrePointService;
import com.bookclub.game.genre.GenrePointService.PointAwardResult;
import com.bookclub.game.genre.PointPolicy;
import com.bookclub.game.heroine.HeroineDtos.UnlockedHeroineResponse;
import com.bookclub.game.user.User;
import com.bookclub.game.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BookService {

    private final BookSearchClient bookClient;
    private final BookGenreResolver genreResolver;
    private final BookRepository bookRepository;
    private final UserBookRepository userBookRepository;
    private final UserRepository userRepository;
    private final GenrePointService genrePointService;
    private final PointPolicy pointPolicy;

    @Transactional(readOnly = true)
    public BookSearchResponse search(Long userId, String query, int page) {
        Set<String> mine = userBookRepository.findAllIsbnByUserId(userId);
        BookSearchClient.BookSearchPage result = bookClient.searchPage(query, page);
        List<BookSearchItem> items = result.items().stream()
                .map(b -> {
                    // 목록은 네트워크 호출 없이 가볍게. 정확한 장르는 등록할 때 정해짐
                    Optional<Genre> genre = genreResolver.resolveCheap(b);
                    return BookSearchItem.of(b,
                            genre.map(Genre::getCode).orElse(null),
                            genre.map(Genre::getName).orElse(null),
                            mine.contains(b.isbn13()));
                })
                .toList();
        return new BookSearchResponse(items, result.page(), result.isEnd());
    }

    /**
     * 책 등록 = 읽음 처리 + 장르 점수 적립 + (문턱 넘으면) 히로인 해금.
     * 같은 날 두 번째 책부터 장르 점수 절반 ({@link com.bookclub.game.affection.PacingPolicy#sameDay}).
     * "읽을 책"에 있던 책이면 그 행을 읽음으로 바꿈.
     */
    @Transactional
    public RegisterBookResponse register(Long userId, RegisterBookRequest request) {
        User user = userRepository.getReferenceById(userId);
        Book book = findOrFetch(request.isbn13());

        UserBook userBook = userBookRepository.findByUserIdAndBookIsbn13(userId, book.getIsbn13())
                .orElseGet(() -> UserBook.wantToRead(user, book, null));
        if (userBook.getStatus() == UserBookStatus.READ && userBook.getId() != null) {
            throw ApiException.conflict("ALREADY_READ", "이미 등록한 책이에요.");
        }

        Genre genre = book.getGenre();
        long nthToday = userBookRepository.countByUserIdAndStatusAndReadAtGreaterThanEqual(
                userId, UserBookStatus.READ, java.time.LocalDate.now().atStartOfDay());
        // 같은 날 두 번째 책부터 절반 (몰아서 등록해도 부원이 한꺼번에 합류하지 않게)
        int points = genre == null ? 0
                : com.bookclub.game.affection.PacingPolicy.sameDay(pointPolicy.pointsForBook(request.review()), nthToday);
        userBook.markRead(request.rating(), blankToNull(request.review()), points);
        userBookRepository.save(userBook);

        if (genre == null) {
            return new RegisterBookResponse(UserBookResponse.from(userBook), null, null, 0, 0, 0,
                    pointPolicy.unlockThreshold(), List.of());
        }
        PointAwardResult award = genrePointService.award(user, genre, points);
        return new RegisterBookResponse(
                UserBookResponse.from(userBook),
                award.genreCode(), award.genreName(), award.pointsAdded(),
                award.scoreBefore(), award.scoreAfter(), award.threshold(),
                award.unlockedHeroines().stream().map(UnlockedHeroineResponse::from).toList());
    }

    @Transactional
    public UserBookResponse addWantToRead(Long userId, WantToReadRequest request) {
        if (userBookRepository.findByUserIdAndBookIsbn13(userId, request.isbn13()).isPresent()) {
            throw ApiException.conflict("ALREADY_ON_SHELF", "이미 서재에 있는 책이에요.");
        }
        User user = userRepository.getReferenceById(userId);
        Book book = findOrFetch(request.isbn13());
        return UserBookResponse.from(userBookRepository.save(UserBook.wantToRead(user, book, request.recommendedBy())));
    }

    @Transactional(readOnly = true)
    public List<UserBookResponse> myBooks(Long userId, UserBookStatus status) {
        return userBookRepository.findAllByUserIdAndStatusOrderByCreatedAtDesc(userId, status).stream()
                .map(UserBookResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserBookResponse myBook(Long userId, Long userBookId) {
        return userBookRepository.findByIdAndUserId(userBookId, userId)
                .map(UserBookResponse::from)
                .orElseThrow(() -> ApiException.notFound("BOOK_NOT_FOUND", "서재에 없는 책이에요."));
    }

    /** DB에 있으면 그대로, 없으면 도서 API에서 가져와 장르 판별 후 저장 */
    @Transactional
    public Book findOrFetch(String isbn13) {
        return bookRepository.findByIsbn13(isbn13).orElseGet(() -> {
            BookInfo a = bookClient.lookup(isbn13)
                    .orElseThrow(() -> ApiException.notFound("BOOK_NOT_FOUND", "책 정보를 찾지 못했어요."));
            Genre genre = genreResolver.resolveFull(a).orElse(null);
            return bookRepository.save(new Book(a.isbn13(), a.title(), a.author(), a.publisher(), a.cover(),
                    a.categoryName(), a.pubDate(), truncate(a.description(), 2000), genre));
        });
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
