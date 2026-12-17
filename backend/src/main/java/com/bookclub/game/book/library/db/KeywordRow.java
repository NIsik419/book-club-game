package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient.LibraryKeyword;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 도서 키워드 한 개 */
@Getter
@Entity
@Table(name = "library_book_keyword", indexes = @Index(columnList = "isbn13"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class KeywordRow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String isbn13;
    @Column(nullable = false, length = 300)
    private String word;
    @Column(nullable = false)
    private double weight;
    @Column(name = "imported_at", nullable = false)
    private Instant importedAt;

    KeywordRow(String isbn13, LibraryKeyword k, Instant importedAt) {
        this.isbn13 = isbn13;
        this.word = StoredBook.cut(k.word(), 300);
        this.weight = k.weight();
        this.importedAt = importedAt;
    }
}
