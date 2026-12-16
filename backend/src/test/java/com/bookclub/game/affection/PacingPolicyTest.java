package com.bookclub.game.affection;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PacingPolicyTest {

    @Test
    void 같은_날_두번째부터_절반_올림_최소1() {
        assertThat(PacingPolicy.sameDay(15, 0)).isEqualTo(15);
        assertThat(PacingPolicy.sameDay(15, 1)).isEqualTo(8);
        assertThat(PacingPolicy.sameDay(15, 4)).isEqualTo(8);
        assertThat(PacingPolicy.sameDay(1, 2)).isEqualTo(1);
        assertThat(PacingPolicy.sameDay(0, 2)).isZero();
    }

    @Test
    void 읽는_중_기록은_메모가_5자_이상이면_하나_더() {
        assertThat(PacingPolicy.logAffection(null)).isEqualTo(1);
        assertThat(PacingPolicy.logAffection("재밌다")).isEqualTo(1);
        assertThat(PacingPolicy.logAffection("범인이 누군지 알겠다")).isEqualTo(2);
    }

    @Test
    void 기록_장르점수는_책_한권에_10까지() {
        assertThat(PacingPolicy.logGenrePoints(0)).isEqualTo(1);
        assertThat(PacingPolicy.logGenrePoints(9)).isEqualTo(1);
        assertThat(PacingPolicy.logGenrePoints(10)).isZero();
    }

    @Test
    void 합류_3주_전엔_45_바로_아래까지만() {
        assertThat(PacingPolicy.gateMax(30, 0L)).isEqualTo(44);
        assertThat(PacingPolicy.gateMax(30, 21L)).isEqualTo(69);
        assertThat(PacingPolicy.gateMax(80, 50L)).isEqualTo(99);
        assertThat(PacingPolicy.gateMax(80, 63L)).isEqualTo(Integer.MAX_VALUE);
        assertThat(PacingPolicy.gateMax(30, null)).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void 주간_상한과_날짜_조건을_넘친_건_책갈피로() {
        assertThat(PacingPolicy.split(6, 20, 10, 30L)).isEqualTo(new PacingPolicy.Split(4, 2)); // 주간 14 중 10 씀
        assertThat(PacingPolicy.split(6, 42, 0, 5L)).isEqualTo(new PacingPolicy.Split(2, 4));  // 44 에서 멈춤
        assertThat(PacingPolicy.split(6, 44, 0, 5L)).isEqualTo(new PacingPolicy.Split(0, 6));
        assertThat(PacingPolicy.split(6, 44, 0, 21L)).isEqualTo(new PacingPolicy.Split(6, 0));
    }

    @Test
    void 날짜_조건에_걸린_다음_단계는_남은_날을_알려준다() {
        assertThat(PacingPolicy.daysUntilGateOpens(44, 5L)).isEqualTo(16);
        assertThat(PacingPolicy.daysUntilGateOpens(30, 5L)).isEqualTo(16);
        assertThat(PacingPolicy.daysUntilGateOpens(20, 5L)).isNull(); // 다음 단계 25 는 조건 없음
        assertThat(PacingPolicy.daysUntilGateOpens(50, 50L)).isNull();
        assertThat(PacingPolicy.daysUntilGateOpens(100, 70L)).isNull();
    }
}
