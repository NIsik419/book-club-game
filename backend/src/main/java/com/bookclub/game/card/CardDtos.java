package com.bookclub.game.card;

import java.time.LocalDateTime;
import java.util.List;

public final class CardDtos {

    private CardDtos() {
    }

    /**
     * 도감 한 칸. 안 가진 카드는 등급·해금 조건만 보이고 제목·대사·그림은 null.
     * 아직 합류 안 한 부원이면 이름도 null (실루엣)
     */
    public record CardView(
            String code,
            String heroineCode,
            String heroineName,
            String genreCode,
            int stage,
            String stageName,
            int threshold,
            CardRarity rarity,
            List<String> unlocks,   // 이 단계에서 같이 열리는 것 (의상, 이벤트 등)
            boolean owned,
            boolean isNew,
            LocalDateTime obtainedAt,
            String title,
            String quote,
            String art
    ) {
    }

    /** 도감 화면: 부원별 묶음 */
    public record HeroineCards(String heroineCode, String heroineName, String genreCode, boolean unlocked,
                               int affection, int stage, String stageName, Integer nextThreshold,
                               List<CardView> cards) {
    }

    public record CollectionResponse(int owned, int total, List<HeroineCards> heroines) {
    }
}
