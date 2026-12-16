package com.bookclub.game.recommend;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdultBookFilterTest {

    @Test
    void 성인_표시가_있는_책만_거른다() {
        assertThat(AdultBookFilter.isAdult("어떤 만화 [19금]", null)).isTrue();
        assertThat(AdultBookFilter.isAdult("밤의 이야기 (19+)", null)).isTrue();
        assertThat(AdultBookFilter.isAdult("성인만화 모음", "")).isTrue();
        assertThat(AdultBookFilter.isAdult("평범한 제목", "19세 미만 구독 불가 작품입니다.")).isTrue();

        assertThat(AdultBookFilter.isAdult("성인 ADHD 안내서", "성인 100명을 상담했다")).isFalse();
        assertThat(AdultBookFilter.isAdult("에로스의 종말", "19세 이상 남녀를 조사했다")).isFalse();
        assertThat(AdultBookFilter.isAdult("1984", null)).isFalse();
    }
}
