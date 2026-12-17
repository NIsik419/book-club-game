package com.bookclub.game.book.library.db;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface KeywordRepository extends JpaRepository<KeywordRow, Long> {

    List<KeywordRow> findByIsbn13OrderByWeightDescIdAsc(String isbn13);

    boolean existsByIsbn13(String isbn13);
}
