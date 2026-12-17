package com.bookclub.game.shop;

import com.bookclub.game.common.ApiException;
import com.bookclub.game.shop.ShopDtos.BookmarkLogView;
import com.bookclub.game.shop.ShopDtos.BuyResponse;
import com.bookclub.game.shop.ShopDtos.ShopItemView;
import com.bookclub.game.shop.ShopDtos.ShopResponse;
import com.bookclub.game.shop.ShopItem.ShopItemSpec;
import com.bookclub.game.user.User;
import com.bookclub.game.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ShopService {

    private final UserRepository userRepository;
    private final BookmarkLogRepository bookmarkLogRepository;

    @Transactional(readOnly = true)
    public ShopResponse getShop(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "사용자를 찾을 수 없어요."));
        List<ShopItemView> items = Arrays.stream(ShopItem.values())
                .map(ShopItemView::from)
                .toList();
        List<BookmarkLogView> history = bookmarkLogRepository.findTop50ByUserIdOrderByCreatedAtDescIdDesc(userId)
                .stream()
                .map(BookmarkLogView::from)
                .toList();
        return new ShopResponse(user.getBookmarks(), items, history);
    }

    @Transactional
    public BuyResponse buy(Long userId, String itemId) {
        ShopItem item = ShopItem.findById(itemId)
                .orElseThrow(() -> ApiException.notFound("SHOP_ITEM_NOT_FOUND", "없는 상점 항목이에요."));
        return buyItem(userId, item.toSpec());
    }

    @Transactional
    BuyResponse buyItem(Long userId, ShopItemSpec item) {
        if (!item.enabled()) {
            throw ApiException.badRequest("SHOP_ITEM_DISABLED", "아직 준비 중인 항목이에요.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "사용자를 찾을 수 없어요."));

        int price = Math.max(0, item.price());
        if (price > 0) {
            int updated = userRepository.spendBookmarks(userId, price);
            if (updated == 0) {
                throw ApiException.badRequest("NOT_ENOUGH_BOOKMARKS", "책갈피가 부족해요.");
            }
            bookmarkLogRepository.save(new BookmarkLog(userId, -price, item.name() + " 사용"));
        }

        int remaining = userRepository.findById(userId)
                .map(User::getBookmarks)
                .orElse(user.getBookmarks());
        return new BuyResponse(item.id(), item.name(), price, remaining);
    }
}
