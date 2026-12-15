package com.bookclub.game.heroine;

import com.bookclub.game.genre.Genre;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Arrays;
import java.util.List;

/**
 * 히로인 마스터 데이터 (시드로 들어감).
 * 이미지는 프론트 public/assets/heroines/{code}/ 아래에 둠.
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Heroine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 영문 소문자 코드. 프론트 이미지 폴더 이름과 같음 (예: seoha) */
    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 30)
    private String name;

    /** 예: "부장", "1학년" */
    @Column(length = 30)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "genre_code")
    private Genre genre;

    /** LLM 시스템 프롬프트에 들어갈 성격 설명 */
    @Column(nullable = false, length = 500)
    private String personality;

    /** 로비 말풍선 기본 대사 */
    @Column(nullable = false, length = 200)
    private String greeting;

    /** 첫 만남 스토리. 한 줄 = 대사 한 컷, "화자|대사" 형식 */
    @Column(nullable = false, length = 4000)
    private String firstMeetStory;

    /** 처음부터 해금 (서하 부장) */
    private boolean unlockedByDefault;

    private int sortOrder;

    public Heroine(String code, String name, String title, Genre genre, String personality, String greeting,
                   String firstMeetStory, boolean unlockedByDefault, int sortOrder) {
        this.code = code;
        this.name = name;
        this.title = title;
        this.genre = genre;
        this.personality = personality;
        this.greeting = greeting;
        this.firstMeetStory = firstMeetStory;
        this.unlockedByDefault = unlockedByDefault;
        this.sortOrder = sortOrder;
    }

    public List<String> storyLines() {
        return Arrays.stream(firstMeetStory.split("\n")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
}
