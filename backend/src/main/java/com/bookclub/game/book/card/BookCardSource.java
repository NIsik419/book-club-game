package com.bookclub.game.book.card;

import java.util.Optional;

/**
 * 책 내용 카드를 가져오는 곳. 기본 구현은 위키백과({@link WikipediaBookCardSource}).
 * 다른 소스(자체 DB, 다른 위키 등)는 이 인터페이스만 구현하고 book-card.source 로 고르면 된다.
 * 못 찾거나 실패해도 예외 대신 empty — 카드가 없어도 독후감 답장은 나가야 한다.
 */
public interface BookCardSource {

    Optional<BookCard> find(String title, String author);
}
