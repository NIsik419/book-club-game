package com.bookclub.game.book.debate;

import com.bookclub.game.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** ISBN 당 한 번 만든 토론거리 (JSON). 항목이 하나도 안 남은 결과도 저장해서 다시 만들지 않는다 */
@Getter
@Entity
@Table(name = "book_debate_card")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookDebateCardEntry extends BaseTimeEntity {

    @Id
    @Column(length = 13)
    private String isbn13;

    @Column(nullable = false, length = 20000)
    private String json;

    public BookDebateCardEntry(String isbn13, String json) {
        this.isbn13 = isbn13;
        this.json = json;
    }
}
