package com.bookclub.game.user;

import com.bookclub.game.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 30)
    private String nickname;

    /** 프롤로그(서하 "어서 와, 신입!")를 봤는지 */
    private boolean prologueSeen;

    /** 첫 책 등록 튜토리얼을 끝냈는지 */
    private boolean tutorialDone;

    public User(String email, String passwordHash, String nickname) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
    }

    public void markPrologueSeen() {
        this.prologueSeen = true;
    }

    public void markTutorialDone() {
        this.tutorialDone = true;
    }
}
