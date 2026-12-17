package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 인기대출 한 줄. (period, kdc) 묶음 단위로 통째로 갈아끼운다 */
@Getter
@Entity
@Table(name = "library_popular_loan", indexes = @Index(columnList = "period, kdc, page_no"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PopularLoanRow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** recent30 | year */
    @Column(nullable = false, length = 10)
    private String period;
    @Column(nullable = false, length = 10)
    private String kdc;
    @Column(name = "page_no", nullable = false)
    private int pageNo;
    /** 쪽 안에서 받은 순서 (ranking 이 안 오는 응답에서도 순서를 지킴) */
    @Column(nullable = false)
    private int seq;
    @Embedded
    private StoredBook book;
    @Column(name = "imported_at", nullable = false)
    private Instant importedAt;

    PopularLoanRow(String period, String kdc, int pageNo, int seq, LibraryBook book, Instant importedAt) {
        this.period = period;
        this.kdc = kdc;
        this.pageNo = pageNo;
        this.seq = seq;
        this.book = new StoredBook(book);
        this.importedAt = importedAt;
    }
}
