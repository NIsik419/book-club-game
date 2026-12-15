package com.bookclub.game.affection;

import com.bookclub.game.card.CardRarity;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AffectionStageTest {

    @Test
    void 단계_경계는_0_10_25_45_70_100() {
        assertThat(AffectionStage.of(0).number()).isEqualTo(0);
        assertThat(AffectionStage.of(9).number()).isEqualTo(0);
        assertThat(AffectionStage.of(10).number()).isEqualTo(1);
        assertThat(AffectionStage.of(24).number()).isEqualTo(1);
        assertThat(AffectionStage.of(25).number()).isEqualTo(2);
        assertThat(AffectionStage.of(45).number()).isEqualTo(3);
        assertThat(AffectionStage.of(69).number()).isEqualTo(3);
        assertThat(AffectionStage.of(70).number()).isEqualTo(4);
        assertThat(AffectionStage.of(100).number()).isEqualTo(5);
        assertThat(AffectionStage.of(250).number()).isEqualTo(5); // 100 넘어도 5단계
    }

    @Test
    void 카드_등급은_R_R_SR_SR_SAR() {
        assertThat(AffectionStage.STRANGER.cardRarity()).isNull();
        assertThat(AffectionStage.byNumber(1).cardRarity()).isEqualTo(CardRarity.R);
        assertThat(AffectionStage.byNumber(2).cardRarity()).isEqualTo(CardRarity.R);
        assertThat(AffectionStage.byNumber(3).cardRarity()).isEqualTo(CardRarity.SR);
        assertThat(AffectionStage.byNumber(4).cardRarity()).isEqualTo(CardRarity.SR);
        assertThat(AffectionStage.byNumber(5).cardRarity()).isEqualTo(CardRarity.SAR);
    }

    @Test
    void 다음_단계와_한번에_넘은_단계들() {
        assertThat(AffectionStage.ACQUAINTANCE.next()).isEqualTo(AffectionStage.BOOK_FRIEND);
        assertThat(AffectionStage.SOULMATE.next()).isNull();
        assertThat(AffectionStage.passed(AffectionStage.STRANGER, AffectionStage.BOOK_FRIEND))
                .containsExactly(AffectionStage.ACQUAINTANCE, AffectionStage.BOOK_FRIEND);
        assertThat(AffectionStage.passed(AffectionStage.SPECIAL, AffectionStage.SPECIAL)).isEmpty();
    }
}
