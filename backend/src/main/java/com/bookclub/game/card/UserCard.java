package com.bookclub.game.card;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 유저가 가진 카드. seen=false 면 아직 획득 연출을 안 본 카드 */
@Getter
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"userId", "cardCode"}),
        indexes = @Index(columnList = "userId, seen"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserCard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 40)
    private String cardCode;

    @Column(nullable = false, length = 30)
    private String heroineCode;

    @Column(nullable = false)
    private LocalDateTime obtainedAt;

    private boolean seen;

    public UserCard(Long userId, CardDefinition card) {
        this.userId = userId;
        this.cardCode = card.code();
        this.heroineCode = card.heroineCode();
        this.obtainedAt = LocalDateTime.now();
    }

    public void markSeen() {
        this.seen = true;
    }
}
