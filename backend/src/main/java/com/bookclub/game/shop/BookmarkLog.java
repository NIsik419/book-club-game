package com.bookclub.game.shop;

import com.bookclub.game.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 책갈피 획득(+) / 사용(-) 이력.
 */
@Getter
@Entity
@Table(name = "bookmark_log", indexes = {
        @Index(name = "idx_bookmark_log_user_created", columnList = "userId, createdAt")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookmarkLog extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 양수: 획득, 음수: 사용 */
    @Column(nullable = false)
    private int amount;

    @Column(nullable = false, length = 120)
    private String reason;

    public BookmarkLog(Long userId, int amount, String reason) {
        this.userId = userId;
        this.amount = amount;
        this.reason = reason;
    }
}
