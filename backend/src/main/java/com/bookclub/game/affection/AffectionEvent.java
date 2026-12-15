package com.bookclub.game.affection;

import com.bookclub.game.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 호감도 변동 기록. 하루 상한 계산과 치팅 추적용 */
@Getter
@Entity
@Table(indexes = @Index(columnList = "userId, heroineCode, createdAt"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AffectionEvent extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 30)
    private String heroineCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AffectionSource source;

    private int delta;

    /** 출처 객체 id (독후감이면 reflection id) */
    private Long refId;

    public AffectionEvent(Long userId, String heroineCode, AffectionSource source, int delta, Long refId) {
        this.userId = userId;
        this.heroineCode = heroineCode;
        this.source = source;
        this.delta = delta;
        this.refId = refId;
    }
}
