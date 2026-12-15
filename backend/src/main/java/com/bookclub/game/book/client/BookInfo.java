package com.bookclub.game.book.client;

/**
 * 도서 검색 결과 한 권 (우리가 쓰는 필드만). 어떤 제공자(stub, kakao)든 이 모양으로 맞춰 돌려줌.
 * categoryName 은 제공자가 카테고리를 주지 않으면(카카오) null — 장르는 BookGenreResolver 가 보완.
 */
public record BookInfo(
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
