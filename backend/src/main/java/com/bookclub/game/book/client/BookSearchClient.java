package com.bookclub.game.book.client;

import java.util.List;
import java.util.Optional;

/**
 * 도서 검색 추상화 (알라딘 Open API 가 닫혀서 교체).
 * book.provider=stub (기본) → {@link StubBookClient}, book.provider=kakao → {@link KakaoBookClient}
 */
public interface BookSearchClient {

    List<BookInfo> search(String query);

    Optional<BookInfo> lookup(String isbn13);
}
