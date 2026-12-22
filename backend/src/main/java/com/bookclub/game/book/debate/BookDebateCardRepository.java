package com.bookclub.game.book.debate;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BookDebateCardRepository extends JpaRepository<BookDebateCardEntry, String> {
}
