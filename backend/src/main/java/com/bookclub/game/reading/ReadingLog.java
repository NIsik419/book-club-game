package com.bookclub.game.reading;

import com.bookclub.game.book.UserBook;
import com.bookclub.game.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** "오늘 읽었어" 기록 한 줄. 책 한 권에 하루 1개 */
@Getter
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_book_id", "log_date"}),
        indexes = @Index(columnList = "userId, logDate"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReadingLog extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_book_id")
    private UserBook userBook;

    /** 기록한 날 ("day" 는 H2 예약어라 피함) */
    @Column(nullable = false)
    private LocalDate logDate;

    @Column(length = 100)
    private String memo;

    /** 이 기록을 받은 부원 (점수를 못 받은 기록이면 null) */
    @Column(length = 30)
    private String heroineCode;

    private int affectionDelta;

    private int genrePoints;

    public ReadingLog(Long userId, UserBook userBook, LocalDate day, String memo) {
        this.userId = userId;
        this.userBook = userBook;
        this.logDate = day;
        this.memo = memo;
    }

    public void reward(String heroineCode, int affectionDelta, int genrePoints) {
        this.heroineCode = heroineCode;
        this.affectionDelta = affectionDelta;
        this.genrePoints = genrePoints;
    }
}
