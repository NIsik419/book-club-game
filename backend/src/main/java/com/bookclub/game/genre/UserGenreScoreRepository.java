package com.bookclub.game.genre;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserGenreScoreRepository extends JpaRepository<UserGenreScore, Long> {
    Optional<UserGenreScore> findByUserIdAndGenreCode(Long userId, String genreCode);

    List<UserGenreScore> findAllByUserId(Long userId);
}
