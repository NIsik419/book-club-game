package com.bookclub.game.card;

/**
 * 카드 한 장의 고정 데이터. 코드는 "{히로인}-{단계}" (예: chaerin-3).
 * art 는 프론트 public 아래 경로. 아직 그림이 없으면 null → 프론트가 서 있는 그림으로 대신 보여 줌
 */
public record CardDefinition(
        String code,
        String heroineCode,
        int stage,
        CardRarity rarity,
        String title,
        String quote,
        String art
) {
}
