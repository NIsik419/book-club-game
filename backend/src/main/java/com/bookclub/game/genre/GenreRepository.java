package com.bookclub.game.genre;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GenreRepository extends JpaRepository<Genre, String> {
    List<Genre> findAllByOrderBySortOrderAsc();
}
