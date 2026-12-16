package com.bookclub.game.reflection;

import com.bookclub.game.book.UserBook;
import com.bookclub.game.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 책 한 권당 독후감 1개 (user_book_id unique) */
@Getter
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = "user_book_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookReflection extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_book_id")
    private UserBook userBook;

    @Column(nullable = false, length = 30)
    private String heroineCode;

    @Column(nullable = false, length = 1000)
    private String text;

    @Column(nullable = false, length = 64)
    private String textHash;

    /** 같은 문장 재사용 등 서버 검사에 걸리면 true → Q=0.8 */
    private boolean sloppy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReflectionStatus status;

    /** 답장 전체(대사, 선택지의 tone·reaction 포함) JSON. 태그와 반응은 서버에만 있고 응답에 안 나감 */
    @Column(nullable = false, columnDefinition = "text")
    private String llmOutput;

    private Integer chosenChoiceId;

    private Integer affectionDelta;

    @Column(length = 40)
    private String model;

    /** 독후감 없이 "그 책 어땠어?" 로 넘어간 경우 true. 예전 행은 null 이라 Boolean */
    private Boolean skipped;

    public BookReflection(Long userId, UserBook userBook, String heroineCode, String text, String textHash,
                          boolean sloppy, ReflectionStatus status, String llmOutput, String model) {
        this.userId = userId;
        this.userBook = userBook;
        this.heroineCode = heroineCode;
        this.text = text;
        this.textHash = textHash;
        this.sloppy = sloppy;
        this.status = status;
        this.llmOutput = llmOutput;
        this.model = model;
    }

    public static BookReflection skipped(Long userId, UserBook userBook, String heroineCode, String llmOutput) {
        BookReflection r = new BookReflection(userId, userBook, heroineCode, "", "skip", false,
                ReflectionStatus.ANSWERED, llmOutput, null);
        r.skipped = true;
        return r;
    }

    public boolean isSkipped() {
        return Boolean.TRUE.equals(skipped);
    }

    public void choose(int choiceId, int affectionDelta) {
        this.chosenChoiceId = choiceId;
        this.affectionDelta = affectionDelta;
        this.status = ReflectionStatus.CHOSEN;
    }
}
