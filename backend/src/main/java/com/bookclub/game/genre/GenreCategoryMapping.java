package com.bookclub.game.genre;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 알라딘 categoryName 접두사 → 게임 장르.
 * 예: "국내도서>소설/시/희곡>추리/미스터리소설" → MYSTERY
 * 가장 긴 접두사가 이김 (GenreMapper 참고).
 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GenreCategoryMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 200)
    private String categoryPrefix;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "genre_code")
    private Genre genre;

    public GenreCategoryMapping(String categoryPrefix, Genre genre) {
        this.categoryPrefix = categoryPrefix;
        this.genre = genre;
    }
}
