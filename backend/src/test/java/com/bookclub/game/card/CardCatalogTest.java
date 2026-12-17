package com.bookclub.game.card;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CardCatalogTest {

    private final CardCatalog catalog = new CardCatalog();

    @Test
    void 부원마다_5장씩_40장() {
        assertThat(catalog.all()).hasSize(8 * 5);
        for (String h : CardCatalog.HEROINES) {
            assertThat(catalog.upTo(h, 5)).extracting(CardDefinition::stage).containsExactly(1, 2, 3, 4, 5);
        }
    }

    @Test
    void 채린_카드는_전용_문구와_그림() {
        CardDefinition sar = catalog.forStage("chaerin", 5).orElseThrow();
        assertThat(sar.code()).isEqualTo("chaerin-5");
        assertThat(sar.rarity()).isEqualTo(CardRarity.SAR);
        assertThat(sar.title()).isEqualTo("마지막 페이지");
        assertThat(sar.art()).isEqualTo("/assets/heroines/chaerin/unlock.webp");
        assertThat(catalog.forStage("chaerin", 3).orElseThrow().rarity()).isEqualTo(CardRarity.SR);
    }

    @Test
    void 카드_그림_경로는_프론트에_있는_파일() {
        assertThat(catalog.all()).extracting(CardDefinition::art).filteredOn(java.util.Objects::nonNull)
                .isNotEmpty()
                .allSatisfy(art -> assertThat(java.nio.file.Path.of("../frontend/public" + art)).exists());
    }

    @Test
    void 단계_이하_카드만() {
        assertThat(catalog.upTo("seoha", 0)).isEmpty();
        assertThat(catalog.upTo("seoha", 2)).extracting(CardDefinition::code).containsExactly("seoha-1", "seoha-2");
    }
}
