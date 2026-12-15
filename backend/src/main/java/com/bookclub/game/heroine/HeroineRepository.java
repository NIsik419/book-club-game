package com.bookclub.game.heroine;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HeroineRepository extends JpaRepository<Heroine, Long> {

    @EntityGraph(attributePaths = "genre")
    List<Heroine> findAllByOrderBySortOrderAsc();

    @EntityGraph(attributePaths = "genre")
    Optional<Heroine> findByCode(String code);
}
