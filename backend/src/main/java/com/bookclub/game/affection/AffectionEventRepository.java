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

    /** 주간 상한용: 출처 상관없이 그 부원에게 준 호감도 합 */
    @Query("""
            select coalesce(sum(e.delta), 0) from AffectionEvent e
            where e.userId = :userId and e.heroineCode = :heroineCode and e.createdAt >= :since
            """)
    int sumAllSince(@Param("userId") Long userId, @Param("heroineCode") String heroineCode,
                    @Param("since") LocalDateTime since);

    /** 같은 날 몇 번째 독후감인지 (부원 상관없이) */
    long countByUserIdAndSourceAndCreatedAtGreaterThanEqual(Long userId, AffectionSource source, LocalDateTime since);

    boolean existsByUserIdAndHeroineCodeAndSourceAndCreatedAtGreaterThanEqual(
            Long userId, String heroineCode, AffectionSource source, LocalDateTime since);
}
