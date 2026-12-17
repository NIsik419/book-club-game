package com.bookclub.game.book;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.book.BookDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/books")
@RequiredArgsConstructor
public class BookController {

    private final BookService bookService;

    /** 책 검색 (카카오/스텁, 1-based page, max 50) */
    @GetMapping("/search")
    public BookSearchResponse search(@AuthenticationPrincipal AuthUser authUser,
                                     @RequestParam("q") String query,
                                     @RequestParam(defaultValue = "1") int page) {
        return bookService.search(authUser.id(), query, page);
    }

    /** 책 등록 (읽음 + 점수 + 해금) */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterBookResponse register(@AuthenticationPrincipal AuthUser authUser,
                                         @Valid @RequestBody RegisterBookRequest request) {
        return bookService.register(authUser.id(), request);
    }

    /** 읽을 책 책꽂이에 담기 (추천 카드 등) */
    @PostMapping("/want")
    @ResponseStatus(HttpStatus.CREATED)
    public UserBookResponse wantToRead(@AuthenticationPrincipal AuthUser authUser,
                                       @Valid @RequestBody WantToReadRequest request) {
        return bookService.addWantToRead(authUser.id(), request);
    }

    /** 내 서재: status=READ(기본) | WANT_TO_READ */
    @GetMapping("/me")
    public List<UserBookResponse> myBooks(@AuthenticationPrincipal AuthUser authUser,
                                          @RequestParam(defaultValue = "READ") UserBookStatus status) {
        return bookService.myBooks(authUser.id(), status);
    }

    @GetMapping("/me/{userBookId}")
    public UserBookResponse myBook(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long userBookId) {
        return bookService.myBook(authUser.id(), userBookId);
    }
}
