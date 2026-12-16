package com.bookclub.game.recommend;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Set;

public interface UserRecommendationLogRepository extends JpaRepository<UserRecommendationLog, Long> {

    @Query("select l.isbn13 from UserRecommendationLog l where l.userId = :userId and l.recommendedAt >= :since")
    Set<String> findIsbnsSince(@Param("userId") Long userId, @Param("since") LocalDateTime since);

    @Modifying
    @Query("delete from UserRecommendationLog l where l.userId = :userId and l.recommendedAt < :before")
    void deleteOlderThan(@Param("userId") Long userId, @Param("before") LocalDateTime before);
}
