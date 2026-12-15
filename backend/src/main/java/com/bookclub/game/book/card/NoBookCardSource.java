package com.bookclub.game.book.card;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** book-card.source=none : 외부 조회 없이 카드 없음 (테스트·오프라인용) */
@Component
@ConditionalOnProperty(name = "book-card.source", havingValue = "none")
public class NoBookCardSource implements BookCardSource {

    @Override
    public Optional<BookCard> find(String title, String author) {
        return Optional.empty();
    }
}
