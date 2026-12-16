package com.bookclub.game.genre;

import java.util.Optional;

/**
 * KDC(한국십진분류) 분류번호 → 게임 장르 코드. 정보나루 srchDtlList 의 class_no 에 씀.
 * KDC 는 "소설"까지만 나눠서 추리·SF·판타지는 못 가른다 → 문학(LITERATURE)으로 받고 KeywordGenreClassifier 가 세분화.
 * 8xx 문학은 세 번째 자리가 형식: 1 시, 4 수필, 3 소설 등. 657 은 만화라 만화 부원(SUBCULTURE).
 * (분류 기준은 제안값이라 실제 데이터로 점검 필요 — README 참고)
 */
public final class KdcGenreMapper {

    private KdcGenreMapper() {
    }

    public static Optional<String> map(String classNo) {
        if (classNo == null) return Optional.empty();
        String no = classNo.strip();
        if (no.isEmpty() || !Character.isDigit(no.charAt(0))) return Optional.empty();
        char top = no.charAt(0);
        switch (top) {
            case '8': // 문학
                if (no.length() >= 3 && (no.charAt(2) == '1' || no.charAt(2) == '4')) return Optional.of("ESSAY_POETRY"); // 시, 수필
                return Optional.of("LITERATURE");
            case '3': // 사회과학: 32x 경제·경영은 경제경영, 나머지는 인문
                return Optional.of(no.startsWith("32") ? "BUSINESS_SELFHELP" : "HUMANITIES_SCIENCE");
            case '1': // 철학
            case '2': // 종교
            case '4': // 자연과학
            case '5': // 기술과학
                return Optional.of("HUMANITIES_SCIENCE");
            case '6': // 예술. 657 은 만화(회화 아래)라 만화 부원 쪽
                if (no.startsWith("657")) return Optional.of("SUBCULTURE");
                return Optional.of("HISTORY_ART");
            case '9': // 역사
                return Optional.of("HISTORY_ART");
            default: // 0 총류, 7 언어
                return Optional.empty();
        }
    }

    /** 인기대출 조회에 쓸 KDC 대분류 한 자리. 대응이 없으면 null (전체) */
    public static String popularKdcFor(String genreCode) {
        if (genreCode == null) return null;
        return switch (genreCode) {
            case "LITERATURE", "MYSTERY", "SF_FANTASY", "ESSAY_POETRY" -> "8";
            case "HUMANITIES_SCIENCE" -> "4";
            case "HISTORY_ART" -> "9";
            case "BUSINESS_SELFHELP" -> "3";
            case "SUBCULTURE" -> "6"; // 657 만화가 6(예술) 아래. 받은 뒤 class_no 로 골라냄
            default -> null;
        };
    }
}
