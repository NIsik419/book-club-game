package com.bookclub.game.affection;

import com.bookclub.game.card.CardRarity;

import java.util.List;

/**
 * 호감도 단계. 호감도는 줄지 않으니 단계도 내려가지 않는다.
 * 단계를 넘을 때마다 그 부원 카드 1장 + 아래 보상이 열린다.
 * (말투 친밀도 0~3 은 프롬프트용으로 {@link AffectionPolicy#level(int)} 이 따로 계산)
 */
public enum AffectionStage {

    STRANGER(0, "처음 만난 사이", null, List.of()),
    ACQUAINTANCE(10, "아는 부원", CardRarity.R, List.of("로비 대사가 늘어나요")),
    BOOK_FRIEND(25, "책 친구", CardRarity.R, List.of("이 부원이 책을 추천해 줘요")),
    READING_MATE(45, "독서 메이트", CardRarity.SR, List.of("사복 의상", "개인 이벤트 1: 같이 서점 가기")),
    SPECIAL(70, "특별한 사이", CardRarity.SR, List.of("이름으로 불러 줘요", "개인 이벤트 2: 동아리방에 단둘이")),
    SOULMATE(100, "둘도 없는 사이", CardRarity.SAR, List.of("특별 의상", "마지막 이벤트"));

    private final int threshold;
    private final String label;
    /** 이 단계에 올라서면 받는 카드 등급. 0단계는 카드 없음 */
    private final CardRarity cardRarity;
    private final List<String> unlocks;

    AffectionStage(int threshold, String label, CardRarity cardRarity, List<String> unlocks) {
        this.threshold = threshold;
        this.label = label;
        this.cardRarity = cardRarity;
        this.unlocks = unlocks;
    }

    public int threshold() {
        return threshold;
    }

    public String label() {
        return label;
    }

    public CardRarity cardRarity() {
        return cardRarity;
    }

    public List<String> unlocks() {
        return unlocks;
    }

    /** 0~5 */
    public int number() {
        return ordinal();
    }

    public static AffectionStage of(int affection) {
        AffectionStage result = STRANGER;
        for (AffectionStage s : values()) {
            if (affection >= s.threshold) result = s;
        }
        return result;
    }

    public static AffectionStage byNumber(int number) {
        return values()[number];
    }

    /** 다음 단계. 마지막이면 null */
    public AffectionStage next() {
        return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
    }

    /** from 초과 ~ to 이하 단계들 (한 번에 여러 단계를 넘을 때) */
    public static List<AffectionStage> passed(AffectionStage from, AffectionStage to) {
        return java.util.Arrays.stream(values())
                .filter(s -> s.ordinal() > from.ordinal() && s.ordinal() <= to.ordinal())
                .toList();
    }
}
