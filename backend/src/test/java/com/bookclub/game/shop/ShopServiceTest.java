package com.bookclub.game.shop;

import com.bookclub.game.common.ApiException;
import com.bookclub.game.shop.ShopDtos.BuyResponse;
import com.bookclub.game.shop.ShopDtos.ShopResponse;
import com.bookclub.game.shop.ShopItem.ShopItemSpec;
import com.bookclub.game.user.User;
import com.bookclub.game.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class ShopServiceTest {

    @Autowired
    private ShopService shopService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookmarkLogRepository bookmarkLogRepository;

    private User createUserWithBookmarks(int bookmarks) {
        String email = "shop-" + UUID.randomUUID() + "@test.local";
        User user = new User(email, "hashed", "테스터");
        user.addBookmarks(bookmarks);
        return userRepository.saveAndFlush(user);
    }

    @Test
    void getShop_returnsItemsBookmarksAndHistory() {
        User user = createUserWithBookmarks(7);
        bookmarkLogRepository.saveAndFlush(new BookmarkLog(user.getId(), 7, "윤서하 · 독후감 넘친 호감도"));

        ShopResponse res = shopService.getShop(user.getId());

        assertThat(res.bookmarks()).isEqualTo(7);
        assertThat(res.items()).hasSize(4);
        assertThat(res.items().get(0).id()).isEqualTo("history-log");
        assertThat(res.items().get(0).enabled()).isTrue();
        assertThat(res.items().subList(1, 4)).allMatch(item -> !item.enabled());
        assertThat(res.history()).hasSize(1);
        assertThat(res.history().get(0).amount()).isEqualTo(7);
        assertThat(res.history().get(0).reason()).contains("윤서하");
    }

    @Test
    void buy_withEnoughBookmarks_spendsAndRecordsHistory() {
        User user = createUserWithBookmarks(10);
        ShopItemSpec paidItem = new ShopItemSpec("test-bg", "테스트 배경", "테스트", 4, true);

        BuyResponse res = shopService.buyItem(user.getId(), paidItem);

        assertThat(res.spent()).isEqualTo(4);
        assertThat(res.bookmarks()).isEqualTo(6);
        assertThat(userRepository.findById(user.getId()).orElseThrow().getBookmarks()).isEqualTo(6);

        List<BookmarkLog> logs = bookmarkLogRepository.findTop50ByUserIdOrderByCreatedAtDescIdDesc(user.getId());
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getAmount()).isEqualTo(-4);
        assertThat(logs.get(0).getReason()).contains("테스트 배경");
    }

    @Test
    void buy_withoutEnoughBookmarks_failsAndKeepsBalance() {
        User user = createUserWithBookmarks(2);
        ShopItemSpec paidItem = new ShopItemSpec("test-bg", "테스트 배경", "테스트", 5, true);

        assertThatThrownBy(() -> shopService.buyItem(user.getId(), paidItem))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(apiEx.getCode()).isEqualTo("NOT_ENOUGH_BOOKMARKS");
                });

        assertThat(userRepository.findById(user.getId()).orElseThrow().getBookmarks()).isEqualTo(2);
        assertThat(bookmarkLogRepository.findTop50ByUserIdOrderByCreatedAtDescIdDesc(user.getId())).isEmpty();
    }

    @Test
    void buy_disabledItem_returnsClearError() {
        User user = createUserWithBookmarks(20);

        assertThatThrownBy(() -> shopService.buy(user.getId(), "extra-chat"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(apiEx.getCode()).isEqualTo("SHOP_ITEM_DISABLED");
                    assertThat(apiEx.getMessage()).contains("준비 중");
                });

        assertThat(userRepository.findById(user.getId()).orElseThrow().getBookmarks()).isEqualTo(20);
    }

    @Test
    void buy_concurrentDoubleBuy_neverGoesNegative() throws Exception {
        User user = createUserWithBookmarks(5);
        ShopItemSpec paidItem = new ShopItemSpec("test-double", "테스트 동시구매", "테스트", 4, true);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    go.await(5, TimeUnit.SECONDS);
                    shopService.buyItem(user.getId(), paidItem);
                    successes.incrementAndGet();
                } catch (ApiException ex) {
                    if ("NOT_ENOUGH_BOOKMARKS".equals(ex.getCode())) {
                        insufficient.incrementAndGet();
                    } else {
                        throw ex;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        go.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertThat(successes.get()).isEqualTo(1);
        assertThat(insufficient.get()).isEqualTo(1);
        assertThat(userRepository.findById(user.getId()).orElseThrow().getBookmarks()).isEqualTo(1);
        assertThat(bookmarkLogRepository.findTop50ByUserIdOrderByCreatedAtDescIdDesc(user.getId())).hasSize(1);
    }
}
