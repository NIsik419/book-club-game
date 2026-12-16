package com.bookclub.game.affection;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 호감도 규칙 (순수 계산, DB 없음). 설계: claude-handoff/design-reading-affection-recs.md
 * <pre>Δ = 1 + clamp(round(T × F × Q), 0, 5)</pre>
 * 호감도는 깎이지 않고, 말투가 안 맞아도 최소 +1 (Jimin 12/16 결정).
 * T = 히로인의 말투 선호, F = 책 적합도, Q = 성의 점수(0.8~1.2).
 * 독후감 1회 +2~6이 보통, 히로인별 하루 상한 +10.
 */
@Component
public class AffectionPolicy {

    public static final int DAILY_REFLECTION_CAP = 10;
    /** 상한을 넘은 뒤에도 독후감을 쓰면 주는 쓰기 보너스 */
    public static final int WRITING_BONUS = 1;

    public static final double FIT_OWN_GENRE = 1.5;
    public static final double FIT_ADJACENT = 1.0;
    public static final double FIT_OTHER = 0.7;
    public static final double FIT_RECOMMENDED = 1.8;

    private static final int[] LEVEL_THRESHOLDS = {20, 50, 100};

    /** 말투 선호표 T: DEEP, QUESTION, PLAYFUL, PERSONAL, CHALLENGE 순서 */
    private static final Map<String, int[]> TONE_WEIGHTS = Map.of(
            "seoha", new int[]{3, 1, 1, 2, 1},
            "chaerin", new int[]{1, 2, 1, 0, 3},
            "ara", new int[]{1, 2, 3, 1, 0},
            "jiwoo", new int[]{2, 1, -1, 3, -1},
            "soeun", new int[]{1, 3, -1, 0, 2},
            "history", new int[]{2, 3, 0, 1, 1},
            "otaku", new int[]{2, 1, 2, 3, 1},
            "business", new int[]{1, 1, 0, 2, 2});
    private static final int[] DEFAULT_WEIGHTS = {1, 1, 1, 1, 1};

    /** 담당 장르와 "옆 장르"인 쌍 (F=1.0) */
    private static final List<Set<String>> ADJACENT = List.of(
            Set.of("LITERATURE", "ESSAY_POETRY"),
            Set.of("LITERATURE", "MYSTERY"),
            Set.of("SF_FANTASY", "SUBCULTURE"),
            Set.of("HUMANITIES_SCIENCE", "HISTORY_ART"),
            Set.of("HUMANITIES_SCIENCE", "BUSINESS_SELFHELP"));

    public int toneWeight(String heroineCode, Tone tone) {
        return TONE_WEIGHTS.getOrDefault(heroineCode, DEFAULT_WEIGHTS)[tone.ordinal()];
    }

    /** 책 적합도 F */
    public double bookFit(String heroineGenreCode, String bookGenreCode, boolean recommendedByHeroine) {
        if (recommendedByHeroine) return FIT_RECOMMENDED;
        if (heroineGenreCode == null || bookGenreCode == null) return FIT_OTHER;
        if (heroineGenreCode.equals(bookGenreCode)) return FIT_OWN_GENRE;
        boolean adjacent = ADJACENT.stream().anyMatch(pair -> pair.contains(heroineGenreCode) && pair.contains(bookGenreCode));
        return adjacent ? FIT_ADJACENT : FIT_OTHER;
    }

    /**
     * 성의 점수 Q. 서버 검사(재사용 등)에 걸리면 0.8 고정,
     * 아니면 0.8 + 0.1 × (specific + onBook). LLM 이 움직일 수 있는 폭은 ±20% 뿐.
     */
    public double quality(boolean sloppy, int specific, int onBook) {
        if (sloppy) return 0.8;
        return 0.8 + 0.1 * (clamp(specific, 0, 2) + clamp(onBook, 0, 2));
    }

    /** 독후감 한 번의 원래 호감도 변화량 (하루 상한 적용 전) */
    public int delta(int toneWeight, double fit, double quality) {
        long scaled = Math.round(toneWeight * fit * quality);
        return 1 + (int) clamp(scaled, 0, 5);
    }

    /** 독후감을 건너뛰면 받는 최대치 ("기본 점수") */
    public static final int SKIP_MAX = 2;
    /** 건너뛸 때는 성의 점수를 가장 낮게 본다 */
    public static final double SKIP_QUALITY = 0.8;

    /**
     * 독후감 없이 "그 책 어땠어?" 선택지만 고른 경우. 말투가 잘 맞으면 +2, 아니면 +1.
     * 같은 말투·책이면 독후감을 쓴 쪽(Q ≥ 0.8)이 항상 같거나 더 받는다.
     */
    public int skipDelta(int toneWeight, double fit) {
        return Math.min(delta(toneWeight, fit, SKIP_QUALITY), SKIP_MAX);
    }

    /** 상한 적용: 오늘 이미 받은 양을 넘으면 쓰기 보너스만 */
    public int applyDailyCap(int delta, int alreadyGrantedToday) {
        int remaining = Math.max(0, DAILY_REFLECTION_CAP - alreadyGrantedToday);
        if (remaining == 0) return WRITING_BONUS;
        return Math.min(delta, remaining);
    }

    /** 호감도 단계 0~3 */
    public int level(int affection) {
        int level = 0;
        for (int threshold : LEVEL_THRESHOLDS) {
            if (affection >= threshold) level++;
        }
        return level;
    }

    /** 서버가 고르는 선택지 말투 3개: 좋아하는 것 1, 보통 1, 별로인 것 1. 섞인 순서로 반환 */
    public List<Tone> pickTones(String heroineCode, Random random) {
        List<Tone> all = new ArrayList<>(List.of(Tone.values()));
        int max = all.stream().mapToInt(t -> toneWeight(heroineCode, t)).max().orElse(0);
        int min = all.stream().mapToInt(t -> toneWeight(heroineCode, t)).min().orElse(0);
        Tone liked = randomOf(all.stream().filter(t -> toneWeight(heroineCode, t) == max).toList(), random);
        all.remove(liked);
        Tone disliked = randomOf(all.stream().filter(t -> toneWeight(heroineCode, t) == min).toList(), random);
        if (disliked == null) disliked = randomOf(all, random);
        all.remove(disliked);
        List<Tone> middle = all.stream()
                .filter(t -> toneWeight(heroineCode, t) > min && toneWeight(heroineCode, t) < max).toList();
        Tone neutral = randomOf(middle.isEmpty() ? all : middle, random);

        List<Tone> picked = new ArrayList<>(List.of(liked, neutral, disliked));
        Collections.shuffle(picked, random);
        return picked;
    }

    private static Tone randomOf(List<Tone> list, Random random) {
        return list.isEmpty() ? null : list.get(random.nextInt(list.size()));
    }

    private static long clamp(long v, long lo, long hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** 테스트/디버그용: 모든 태그의 선호도 */
    public Map<Tone, Integer> weights(String heroineCode) {
        Map<Tone, Integer> m = new EnumMap<>(Tone.class);
        for (Tone t : Tone.values()) m.put(t, toneWeight(heroineCode, t));
        return m;
    }
}
