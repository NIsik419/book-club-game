package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import com.bookclub.game.book.library.LibraryClient.RecommendType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 기준 책 한 권에 대한 마니아/다독자 추천 책 한 권 */
@Getter
@Entity
@Table(name = "library_recommendation", indexes = @Index(columnList = "seed_isbn13, type"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class RecommendedRow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "seed_isbn13", nullable = false, length = 20)
    private String seedIsbn13;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RecommendType type;
    @Column(nullable = false)
    private int seq;
    @Embedded
    private StoredBook book;
    @Column(name = "imported_at", nullable = false)
    private Instant importedAt;

    RecommendedRow(String seedIsbn13, RecommendType type, int seq, LibraryBook book, Instant importedAt) {
        this.seedIsbn13 = seedIsbn13;
        this.type = type;
        this.seq = seq;
        this.book = new StoredBook(book);
        this.importedAt = importedAt;
    }
}
