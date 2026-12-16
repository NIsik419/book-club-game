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

    /** 출처 객체 id (독후감이면 reflection id, 읽는 중 기록이면 reading log id) */
    private Long refId;

    /** 주간 상한·날짜 조건 때문에 호감도로 못 들어가고 책갈피로 간 양 */
    // 기존 DB(ddl-auto update)에 붙일 때 이미 있는 행이 0 이 되게 기본값을 둔다
    @Column(nullable = false, columnDefinition = "integer default 0 not null")
    private int overflow;

    public AffectionEvent(Long userId, String heroineCode, AffectionSource source, int delta, Long refId) {
        this(userId, heroineCode, source, delta, refId, 0);
    }

    public AffectionEvent(Long userId, String heroineCode, AffectionSource source, int delta, Long refId, int overflow) {
        this.userId = userId;
        this.heroineCode = heroineCode;
        this.source = source;
        this.delta = delta;
        this.refId = refId;
        this.overflow = overflow;
    }
}
