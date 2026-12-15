package com.bookclub.game.genre;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GenreCategoryMappingRepository extends JpaRepository<GenreCategoryMapping, Long> {

    @EntityGraph(attributePaths = "genre")
    List<GenreCategoryMapping> findAllBy();
}
