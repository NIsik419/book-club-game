package com.bookclub.game.book.library.db;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/** 인기대출 호출 목록의 기대값. 추천 코드와 가져오기 작업이 둘 다 이것과 같아야 DB 에 필요한 게 다 들어간다 */
public final class ExpectedPopularCalls {

    private ExpectedPopularCalls() {
    }

    public static String describe(LocalDate from, LocalDate to, String kdc, int pageNo, int pageSize) {
        String period = from.equals(to.minusDays(30)) ? "30일" : from.equals(to.minusYears(1)) ? "1년"
                : ChronoUnit.DAYS.between(from, to) + "일";
        return period + " kdc=" + kdc + " page=" + pageNo + " size=" + pageSize;
    }

    public static final Set<String> ALL = Set.of(
            "30일 kdc=3 page=1 size=30", "30일 kdc=4 page=1 size=30", "30일 kdc=6 page=1 size=30",
            "30일 kdc=8 page=1 size=30", "30일 kdc=9 page=1 size=30",
            "1년 kdc=1 page=1 size=100", "1년 kdc=1 page=2 size=100", "1년 kdc=1 page=3 size=100",
            "1년 kdc=3 page=1 size=100", "1년 kdc=3 page=2 size=100", "1년 kdc=3 page=3 size=100",
            "1년 kdc=4 page=1 size=100", "1년 kdc=4 page=2 size=100", "1년 kdc=4 page=3 size=100",
            "1년 kdc=6 page=1 size=100", "1년 kdc=6 page=2 size=100", "1년 kdc=6 page=3 size=100",
            "1년 kdc=8 page=1 size=100", "1년 kdc=8 page=2 size=100", "1년 kdc=8 page=3 size=100",
            "1년 kdc=9 page=1 size=100", "1년 kdc=9 page=2 size=100", "1년 kdc=9 page=3 size=100");
}
