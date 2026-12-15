package com.bookclub.game.chat;

import com.bookclub.game.common.BaseTimeEntity;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.user.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(indexes = @Index(columnList = "user_id, heroine_id, id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "heroine_id")
    private Heroine heroine;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ChatRole role;

    @Column(nullable = false, length = 2000)
    private String content;

    public ChatMessage(User user, Heroine heroine, ChatRole role, String content) {
        this.user = user;
        this.heroine = heroine;
        this.role = role;
        this.content = content;
    }
}
