package com.bookclub.game.book.client;

import java.util.List;
import java.util.Optional;

/**
 * 도서 검색 추상화 (알라딘 Open API 가 닫혀서 교체).
 * book.provider=stub (기본) → {@link StubBookClient}, book.provider=kakao → {@link KakaoBookClient}
 */
public interface BookSearchClient {

    /** 책 제목 검색 (사용자가 책을 찾을 때) */
    List<BookInfo> search(String query);

    /** 장르 검색어("추리" 등)로 후보를 찾을 때. 제목에 한정하지 않음. 기본은 제목 검색과 같음 */
    default List<BookInfo> searchByKeyword(String keyword) {
        return search(keyword);
    }

    Optional<BookInfo> lookup(String isbn13);
}
