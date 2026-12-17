package com.bookclub.game.book.library.db;

import org.springframework.data.jpa.repository.JpaRepository;

interface DetailRepository extends JpaRepository<DetailRow, String> {
}
