package com.bookclub.game.book;

import com.bookclub.game.common.BaseTimeEntity;
import com.bookclub.game.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 유저의 서재 한 칸: 읽은 책(평점·한 줄 리뷰) 또는 읽을 책 */
@Getter
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "book_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserBook extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id")
    private Book book;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserBookStatus status;

    /** 1~5 */
    private Integer rating;

    @Column(length = 100)
    private String review;

    private int pointsEarned;

    private LocalDateTime readAt;

    /** 어느 히로인이 추천해서 담았는지 (읽을 책일 때) */
    @Column(length = 30)
    private String recommendedBy;

    public static UserBook wantToRead(User user, Book book, String recommendedBy) {
        UserBook ub = new UserBook();
        ub.user = user;
        ub.book = book;
        ub.status = UserBookStatus.WANT_TO_READ;
        ub.recommendedBy = recommendedBy;
        return ub;
    }

    public void markRead(int rating, String review, int pointsEarned) {
        if (status == UserBookStatus.READ) {
            throw new IllegalStateException("이미 읽은 책");
        }
        this.status = UserBookStatus.READ;
        this.rating = rating;
        this.review = review;
        this.pointsEarned = pointsEarned;
        this.readAt = LocalDateTime.now();
    }
}
