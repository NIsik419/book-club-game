package com.bookclub.game.recommend;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 유저에게 추천으로 보여 준 책. 30일 안에 같은 책을 또 내지 않으려고 남긴다 */
@Getter
@Entity
@Table(indexes = @Index(name = "idx_reclog_user_at", columnList = "user_id, recommended_at"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserRecommendationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 13)
    private String isbn13;

    @Column(name = "recommended_at", nullable = false)
    private LocalDateTime recommendedAt;

    public UserRecommendationLog(Long userId, String isbn13, LocalDateTime recommendedAt) {
        this.userId = userId;
        this.isbn13 = isbn13;
        this.recommendedAt = recommendedAt;
    }
}
