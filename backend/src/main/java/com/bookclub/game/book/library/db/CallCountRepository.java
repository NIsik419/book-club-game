package com.bookclub.game.book.library.db;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;

interface CallCountRepository extends JpaRepository<CallCountRow, LocalDate> {
}
