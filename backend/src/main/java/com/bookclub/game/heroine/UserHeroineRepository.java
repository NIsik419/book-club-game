package com.bookclub.game.heroine;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserHeroineRepository extends JpaRepository<UserHeroine, Long> {

    @EntityGraph(attributePaths = {"heroine", "heroine.genre"})
    List<UserHeroine> findAllByUserId(Long userId);

    @EntityGraph(attributePaths = {"heroine", "heroine.genre"})
    Optional<UserHeroine> findByUserIdAndHeroineCode(Long userId, String code);

    @EntityGraph(attributePaths = "heroine")
    Optional<UserHeroine> findByUserIdAndMainTrue(Long userId);

    @Query("""
            select uh from UserHeroine uh
            join fetch uh.heroine h
            where uh.user.id = :userId and h.genre.code = :genreCode and uh.unlocked = false
            """)
    List<UserHeroine> findLockedByUserAndGenre(@Param("userId") Long userId, @Param("genreCode") String genreCode);
}
