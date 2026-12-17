package com.bookclub.game.shop;

import java.util.Arrays;
import java.util.Optional;

/**
 * 책갈피 상점 항목 (단일 설정 위치).
 * 주간 호감도 상한(PacingPolicy)을 우회하지 않도록 호감도를 직접 올리는 항목은 넣지 않는다.
 */
public enum ShopItem {

    HISTORY_LOG(
            "history-log",
            "책갈피 기록장",
            "책갈피를 모으고 쓴 기록을 한눈에 볼 수 있어요.",
            0,
            true
    ),
    EXTRA_CHAT(
            "extra-chat",
            "대화 한 번 더",
            "부원과 대화를 한 번 더 이어갈 수 있어요.",
            3,
            false
    ),
    LOBBY_BG(
            "lobby-bg",
            "로비 배경 바꾸기",
            "동아리방 분위기를 다른 시간대 배경으로 바꿔요.",
            10,
            false
    ),
    CASUAL_PREVIEW(
            "casual-preview",
            "부원 사복 미리보기",
            "부원의 사복 일러스트를 미리 구경할 수 있어요.",
            15,
            false
    );

    private final String id;
    private final String name;
    private final String description;
    private final int price;
    private final boolean enabled;

    ShopItem(String id, String name, String description, int price, boolean enabled) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
        this.enabled = enabled;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return name;
    }

    public String description() {
        return description;
    }

    public int price() {
        return price;
    }

    public boolean enabled() {
        return enabled;
    }

    public ShopItemSpec toSpec() {
        return new ShopItemSpec(id, name, description, price, enabled);
    }

    public static Optional<ShopItem> findById(String id) {
        return Arrays.stream(values()).filter(item -> item.id.equals(id)).findFirst();
    }

    public record ShopItemSpec(String id, String name, String description, int price, boolean enabled) {
    }
}
