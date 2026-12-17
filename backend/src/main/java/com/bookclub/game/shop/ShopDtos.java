package com.bookclub.game.shop;

import java.time.LocalDateTime;
import java.util.List;

public final class ShopDtos {

    private ShopDtos() {
    }

    public record ShopItemView(
            String id,
            String name,
            String description,
            int price,
            boolean enabled
    ) {
        public static ShopItemView from(ShopItem item) {
            return new ShopItemView(item.id(), item.displayName(), item.description(), item.price(), item.enabled());
        }
    }

    public record BookmarkLogView(
            Long id,
            int amount,
            String reason,
            LocalDateTime createdAt
    ) {
        public static BookmarkLogView from(BookmarkLog log) {
            return new BookmarkLogView(log.getId(), log.getAmount(), log.getReason(), log.getCreatedAt());
        }
    }

    public record ShopResponse(
            int bookmarks,
            List<ShopItemView> items,
            List<BookmarkLogView> history
    ) {
    }

    public record BuyResponse(
            String itemId,
            String itemName,
            int spent,
            int bookmarks
    ) {
    }
}
