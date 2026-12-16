package com.bookclub.game.genre;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GenreHintTest {

    @Test
    void KDC_분류번호로_장르를_정한다() {
        assertThat(KdcGenreMapper.map("813.7")).contains("LITERATURE");  // 한국 소설
        assertThat(KdcGenreMapper.map("843.6")).contains("LITERATURE");  // 영미 소설
        assertThat(KdcGenreMapper.map("811.6")).contains("ESSAY_POETRY"); // 한국 시
        assertThat(KdcGenreMapper.map("814.7")).contains("ESSAY_POETRY"); // 한국 수필
        assertThat(KdcGenreMapper.map("325.1")).contains("BUSINESS_SELFHELP");
        assertThat(KdcGenreMapper.map("320")).contains("BUSINESS_SELFHELP");
        assertThat(KdcGenreMapper.map("340")).contains("HUMANITIES_SCIENCE");
        assertThat(KdcGenreMapper.map("440")).contains("HUMANITIES_SCIENCE");
        assertThat(KdcGenreMapper.map("910")).contains("HISTORY_ART");
        assertThat(KdcGenreMapper.map("650")).contains("HISTORY_ART");
        assertThat(KdcGenreMapper.map("710")).isEmpty(); // 언어
        assertThat(KdcGenreMapper.map(null)).isEmpty();
        assertThat(KdcGenreMapper.map("abc")).isEmpty();
    }

    @Test
    void 인기대출용_KDC_대분류() {
        assertThat(KdcGenreMapper.popularKdcFor("MYSTERY")).isEqualTo("8");
        assertThat(KdcGenreMapper.popularKdcFor("HISTORY_ART")).isEqualTo("9");
        assertThat(KdcGenreMapper.popularKdcFor("SUBCULTURE")).isEqualTo("6"); // 657 만화가 예술(6) 아래
    }

    @Test
    void 키워드로_추리와_SF를_가른다() {
        assertThat(KeywordGenreClassifier.classify("용의자 X의 헌신", "천재 수학자와 형사의 대결, 완벽한 트릭", ""))
                .contains("MYSTERY");
        assertThat(KeywordGenreClassifier.classify("삼체", "외계 문명과 인류, 우주의 위기", "")).contains("SF_FANTASY");
        assertThat(KeywordGenreClassifier.classify("부의 추월차선", "투자와 재테크", "")).contains("BUSINESS_SELFHELP");
        assertThat(KeywordGenreClassifier.classify("평범한 제목", "", "")).isEmpty();
        assertThat(KeywordGenreClassifier.classify((String) null)).isEmpty();
    }
}
