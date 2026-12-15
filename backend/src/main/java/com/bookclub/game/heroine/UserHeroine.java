package com.bookclub.game.heroine;

import com.bookclub.game.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 유저별 히로인 상태: 해금 여부, 호감도, 로비 메인 지정, 첫 만남 스토리 봤는지 */
@Getter
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "heroine_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserHeroine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "heroine_id")
    private Heroine heroine;

    private boolean unlocked;

    private LocalDateTime unlockedAt;

    private int affection;

    /** 로비에 서 있는 메인 히로인 (유저당 1명) */
    private boolean main;

    private boolean firstMeetSeen;

    public UserHeroine(User user, Heroine heroine) {
        this.user = user;
        this.heroine = heroine;
        if (heroine.isUnlockedByDefault()) {
            unlock();
            // 기본 히로인(서하)은 프롤로그가 첫 만남 역할
            this.firstMeetSeen = true;
        }
    }

    public void unlock() {
        if (unlocked) return;
        this.unlocked = true;
        this.unlockedAt = LocalDateTime.now();
    }

    public void setMain(boolean main) {
        if (main && !unlocked) {
            throw new IllegalStateException("잠긴 히로인은 메인으로 지정할 수 없음");
        }
        this.main = main;
    }

    public void markFirstMeetSeen() {
        this.firstMeetSeen = true;
    }

    public void addAffection(int amount) {
        this.affection = Math.max(0, this.affection + amount);
    }
}
