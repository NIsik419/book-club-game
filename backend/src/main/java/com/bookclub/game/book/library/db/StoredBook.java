package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 정보나루 책 한 권의 저장용 필드. 이용 조건상 이미지 URL 칸은 두지 않는다 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class StoredBook {

    @Column(nullable = false, length = 20)
    private String isbn13;
    @Column(length = 500)
    private String title;
    @Column(length = 500)
    private String author;
    @Column(length = 300)
    private String publisher;
    @Column(length = 50)
    private String publicationYear;
    @Column(length = 50)
    private String kdcNo;
    @Column(length = 300)
    private String kdcName;
    private Integer loanCount;
    private Integer ranking;

    StoredBook(LibraryBook b) {
        this.isbn13 = cut(b.isbn13(), 20);
        this.title = cut(b.title(), 500);
        this.author = cut(b.author(), 500);
        this.publisher = cut(b.publisher(), 300);
        this.publicationYear = cut(b.publicationYear(), 50);
        this.kdcNo = cut(b.kdcNo(), 50);
        this.kdcName = cut(b.kdcName(), 300);
        this.loanCount = b.loanCount();
        this.ranking = b.ranking();
    }

    LibraryBook toBook() {
        return new LibraryBook(isbn13, title, author, publisher, publicationYear, kdcNo, kdcName, loanCount, ranking);
    }

    static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
