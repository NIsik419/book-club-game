package com.bookclub.game.genre;

import com.bookclub.game.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "genre_code"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserGenreScore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "genre_code")
    private Genre genre;

    private int score;

    public UserGenreScore(User user, Genre genre) {
        this.user = user;
        this.genre = genre;
    }

    public void add(int points) {
        if (points < 0) throw new IllegalArgumentException("points must be >= 0");
        this.score += points;
    }
}
