package com.bookclub.game.recommend;

import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import com.bookclub.game.genre.KdcGenreMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LibraryClassifyTest {

    private static LibraryBook b(String title, String classNo, String classNm) {
        return new LibraryBook("x", title, "a", "p", "2020", classNo, classNm, 1, 1);
    }

    @Test
    void 정보나루_책을_게임_장르로() {
        assertThat(RecommendationService.classify(b("어떤 소설", "813.7", "문학 > 한국문학 > 소설"))).isEqualTo("LITERATURE");
        assertThat(RecommendationService.classify(b("탐정 갈릴레오", "833.6", "문학 > 일본문학 > 소설"))).isEqualTo("MYSTERY");
        assertThat(RecommendationService.classify(b("시집", "811.7", "문학 > 한국문학 > 시"))).isEqualTo("ESSAY_POETRY");
        assertThat(RecommendationService.classify(b("원피스 100", "657.1", "예술 > 회화 > 만화"))).isEqualTo("SUBCULTURE");
        assertThat(RecommendationService.classify(b("서양미술사", "609", "예술"))).isEqualTo("HISTORY_ART");
        assertThat(RecommendationService.classify(b("돈의 심리학", "327.8", "사회과학 > 경제학"))).isEqualTo("BUSINESS_SELFHELP");
        assertThat(RecommendationService.classify(b("모름", null, null))).isNull();
    }

    @Test
    void 만화는_657() {
        assertThat(KdcGenreMapper.map("657.1")).contains("SUBCULTURE");
        assertThat(KdcGenreMapper.map("650")).contains("HISTORY_ART");
        assertThat(KdcGenreMapper.popularKdcFor("SUBCULTURE")).isEqualTo("6");
    }
}
