package com.bookclub.game.book.aladin;

/** 알라딘 검색 결과 한 권 (우리가 쓰는 필드만) */
public record AladinBook(
        String isbn13,
        String title,
        String author,
        String publisher,
        String cover,
        String categoryName,
        String pubDate,
        String description
) {
}
