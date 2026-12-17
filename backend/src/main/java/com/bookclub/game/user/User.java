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

    /** 책갈피: 주간 상한·단계 날짜 조건으로 호감도에 못 들어간 점수. 나중에 의상·소품에 쓴다 */
    // 기존 DB(ddl-auto update)에 붙일 때 이미 있는 행이 0 이 되게 기본값을 둔다
    @Column(nullable = false, columnDefinition = "integer default 0 not null")
    private int bookmarks;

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

    public void addBookmarks(int amount) {
        if (amount > 0) this.bookmarks += amount;
    }

    public void updateNickname(String nickname) {
        this.nickname = nickname;
    }
}
