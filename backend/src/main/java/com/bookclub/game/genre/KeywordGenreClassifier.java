package com.bookclub.game.genre;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 제목·소개글·정보나루 키워드에서 장르를 짐작. 카테고리를 안 주는 카카오 응답을 보완하는 용도.
 * 장르별로 키워드 등장 횟수를 세어 가장 많은 쪽, 동점이면 위에 적은 쪽(더 구체적인 장르)이 이긴다.
 * 소설 전체를 뜻하는 일반 단어("소설")는 일부러 안 넣음 — 그건 KDC 가 문학으로 받는다.
 */
public final class KeywordGenreClassifier {

    private static final Map<String, List<String>> KEYWORDS = new LinkedHashMap<>();

    static {
        KEYWORDS.put("MYSTERY", List.of("추리", "미스터리", "탐정", "살인", "범인", "형사", "수사", "스릴러", "트릭"));
        KEYWORDS.put("SF_FANTASY", List.of("sf", "과학소설", "판타지", "우주", "외계", "마법", "디스토피아", "인공지능", "시간여행"));
        KEYWORDS.put("SUBCULTURE", List.of("만화", "웹툰", "라이트노벨", "라이트 노벨", "라노벨", "웹소설", "애니"));
        KEYWORDS.put("ESSAY_POETRY", List.of("에세이", "산문", "시집", "시인", "필사"));
        KEYWORDS.put("BUSINESS_SELFHELP", List.of("경영", "투자", "재테크", "자기계발", "마케팅", "부자", "습관", "성공"));
        KEYWORDS.put("HISTORY_ART", List.of("역사", "미술", "화가", "예술", "건축", "박물관"));
        KEYWORDS.put("HUMANITIES_SCIENCE", List.of("철학", "심리", "과학", "물리", "뇌과학", "인문", "사회학", "진화"));
    }

    private KeywordGenreClassifier() {
    }

    public static Optional<String> classify(String... texts) {
        StringBuilder sb = new StringBuilder();
        for (String t : texts) {
            if (t != null) sb.append(t).append(' ');
        }
        String haystack = sb.toString().toLowerCase(Locale.ROOT);
        if (haystack.isBlank()) return Optional.empty();

        String best = null;
        int bestScore = 0;
        for (Map.Entry<String, List<String>> e : KEYWORDS.entrySet()) {
            int score = 0;
            for (String k : e.getValue()) {
                score += count(haystack, k);
            }
            if (score > bestScore) { // 동점이면 먼저 나온(구체적인) 장르 유지
                best = e.getKey();
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    private static int count(String haystack, String needle) {
        int count = 0;
        for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + needle.length())) {
            count++;
        }
        return count;
    }
}
