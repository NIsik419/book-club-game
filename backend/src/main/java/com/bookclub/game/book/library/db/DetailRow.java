package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient.LibraryDetail;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 도서 상세: KDC 분류 + 책소개 */
@Getter
@Entity
@Table(name = "library_book_detail")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class DetailRow {

    @Id
    @Column(length = 20)
    private String isbn13;
    @Column(length = 50)
    private String kdcNo;
    @Column(length = 300)
    private String kdcName;
    @Column(length = 10000)
    private String description;
    @Column(name = "imported_at", nullable = false)
    private Instant importedAt;

    DetailRow(String isbn13, LibraryDetail d, Instant importedAt) {
        this.isbn13 = isbn13;
        this.kdcNo = StoredBook.cut(d.kdcNo(), 50);
        this.kdcName = StoredBook.cut(d.kdcName(), 300);
        this.description = StoredBook.cut(d.description(), 10000);
        this.importedAt = importedAt;
    }

    LibraryDetail toDetail() {
        return new LibraryDetail(isbn13, kdcNo, kdcName, description);
    }
}
