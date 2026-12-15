package com.bookclub.game.book;

import com.bookclub.game.common.BaseTimeEntity;
import com.bookclub.game.genre.Genre;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 알라딘에서 가져와 캐시해 두는 책 정보 */
@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Book extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 13)
    private String isbn13;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 300)
    private String author;

    @Column(length = 100)
    private String publisher;

    @Column(length = 500)
    private String coverUrl;

    /** 알라딘 categoryName 원문 (예: 국내도서>소설/시/희곡>추리/미스터리소설) */
    @Column(length = 300)
    private String categoryName;

    @Column(length = 20)
    private String pubDate;

    @Column(length = 2000)
    private String description;

    /** 매핑된 게임 장르. 매핑 없는 카테고리면 null (점수 없음) */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "genre_code")
    private Genre genre;

    public Book(String isbn13, String title, String author, String publisher, String coverUrl,
                String categoryName, String pubDate, String description, Genre genre) {
        this.isbn13 = isbn13;
        this.title = title;
        this.author = author;
        this.publisher = publisher;
        this.coverUrl = coverUrl;
        this.categoryName = categoryName;
        this.pubDate = pubDate;
        this.description = description;
        this.genre = genre;
    }
}
