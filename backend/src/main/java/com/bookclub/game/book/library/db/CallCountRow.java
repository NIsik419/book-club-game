package com.bookclub.game.book.library.db;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/** 가져오기 작업이 그날(한국 시간) 정보나루를 부른 횟수. 같은 날 다시 돌려도 상한을 지키려고 DB 에 둔다 */
@Getter
@Entity
@Table(name = "library_import_calls")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class CallCountRow {

    @Id
    @Column(name = "call_date")
    private LocalDate date;
    @Column(nullable = false)
    private int calls;
    @Column(name = "imported_at", nullable = false)
    private Instant importedAt;

    CallCountRow(LocalDate date) {
        this.date = date;
    }

    void increment(Instant now) {
        calls++;
        importedAt = now;
    }
}
