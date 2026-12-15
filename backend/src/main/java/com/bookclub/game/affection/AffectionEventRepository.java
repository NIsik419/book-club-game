package com.bookclub.game.affection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface AffectionEventRepository extends JpaRepository<AffectionEvent, Long> {

    @Query("""
            select coalesce(sum(e.delta), 0) from AffectionEvent e
            where e.userId = :userId and e.heroineCode = :heroineCode and e.source = :source and e.createdAt >= :since
            """)
    int sumSince(@Param("userId") Long userId, @Param("heroineCode") String heroineCode,
                 @Param("source") AffectionSource source, @Param("since") LocalDateTime since);

    boolean existsByUserIdAndHeroineCodeAndSourceAndCreatedAtGreaterThanEqual(
            Long userId, String heroineCode, AffectionSource source, LocalDateTime since);
}
