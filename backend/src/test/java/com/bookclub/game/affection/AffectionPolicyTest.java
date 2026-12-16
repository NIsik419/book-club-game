package com.bookclub.game.affection;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class AffectionPolicyTest {

    private final AffectionPolicy p = new AffectionPolicy();

    @Test
    void 설계_문서_예시_표와_같다() {
        // 채린, 추리 책, challenge, 성의 높음(Q=1.2) → 6
        assertThat(p.delta(p.toneWeight("chaerin", Tone.CHALLENGE), p.bookFit("MYSTERY", "MYSTERY", false), 1.2)).isEqualTo(6);
        // 채린, personal(T=0) → 1
        assertThat(p.delta(p.toneWeight("chaerin", Tone.PERSONAL), 1.5, 1.0)).isEqualTo(1);
        // 지우, 에세이, playful(T=-1) → 0
        assertThat(p.delta(p.toneWeight("jiwoo", Tone.PLAYFUL), 1.5, 1.0)).isEqualTo(1); // 안 맞아도 최소 +1
        // 서하, 경영서(장르 밖), deep → 3
        assertThat(p.delta(p.toneWeight("seoha", Tone.DEEP), p.bookFit("LITERATURE", "BUSINESS_SELFHELP", false), 1.0)).isEqualTo(3);
    }

    @Test
    void 책_적합도() {
        assertThat(p.bookFit("MYSTERY", "MYSTERY", false)).isEqualTo(1.5);
        assertThat(p.bookFit("MYSTERY", "LITERATURE", false)).isEqualTo(1.0);
        assertThat(p.bookFit("MYSTERY", "BUSINESS_SELFHELP", false)).isEqualTo(0.7);
        assertThat(p.bookFit("MYSTERY", null, false)).isEqualTo(0.7);
        assertThat(p.bookFit("MYSTERY", "BUSINESS_SELFHELP", true)).isEqualTo(1.8);
    }

    @Test
    void 성의_점수는_0점8에서_1점2_사이() {
        assertThat(p.quality(true, 2, 2)).isEqualTo(0.8);
        assertThat(p.quality(false, 0, 0)).isEqualTo(0.8);
        assertThat(p.quality(false, 2, 2)).isCloseTo(1.2, within(1e-9));
        assertThat(p.quality(false, 9, 9)).isCloseTo(1.2, within(1e-9)); // 범위 밖 값은 잘라냄
    }

    @Test
    void 하루_상한은_10이고_넘으면_쓰기_보너스만() {
        assertThat(p.applyDailyCap(6, 0)).isEqualTo(6);
        assertThat(p.applyDailyCap(6, 7)).isEqualTo(3);
        assertThat(p.applyDailyCap(6, 10)).isEqualTo(1);
        assertThat(p.applyDailyCap(0, 12)).isEqualTo(1);
    }

    @Test
    void 선택지_말투는_좋아함_보통_별로인_것_하나씩() {
        for (String code : new String[]{"seoha", "chaerin", "ara", "jiwoo", "soeun", "history", "otaku", "business"}) {
            for (int seed = 0; seed < 30; seed++) {
                var tones = p.pickTones(code, new Random(seed));
                assertThat(new HashSet<>(tones)).hasSize(3);
                int max = p.weights(code).values().stream().mapToInt(i -> i).max().getAsInt();
                int min = p.weights(code).values().stream().mapToInt(i -> i).min().getAsInt();
                assertThat(tones.stream().map(t -> p.toneWeight(code, t))).contains(max, min);
            }
        }
    }

    @Test
    void 호감도_단계() {
        assertThat(p.level(0)).isEqualTo(0);
        assertThat(p.level(19)).isEqualTo(0);
        assertThat(p.level(20)).isEqualTo(1);
        assertThat(p.level(50)).isEqualTo(2);
        assertThat(p.level(100)).isEqualTo(3);
    }

    @Test
    void 건너뛰기는_최대_2점이고_독후감보다_많지_않다() {
        assertThat(p.skipDelta(p.toneWeight("chaerin", Tone.CHALLENGE), 1.5)).isEqualTo(2);
        assertThat(p.skipDelta(p.toneWeight("chaerin", Tone.PERSONAL), 1.5)).isEqualTo(1);
        assertThat(p.skipDelta(p.toneWeight("jiwoo", Tone.PLAYFUL), 1.5)).isEqualTo(1);
        for (Tone t : Tone.values()) {
            for (double f : new double[]{0.7, 1.0, 1.5, 1.8}) {
                int w = p.toneWeight("soeun", t);
                assertThat(p.skipDelta(w, f)).isLessThanOrEqualTo(p.delta(w, f, 0.8)).isBetween(1, 2);
            }
        }
    }
}
