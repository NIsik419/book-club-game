package com.bookclub.game.shop;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.shop.ShopDtos.BuyResponse;
import com.bookclub.game.shop.ShopDtos.ShopResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shop")
@RequiredArgsConstructor
public class ShopController {

    private final ShopService shopService;

    @GetMapping
    public ShopResponse getShop(@AuthenticationPrincipal AuthUser authUser) {
        return shopService.getShop(authUser.id());
    }

    @PostMapping("/{id}/buy")
    public BuyResponse buy(@AuthenticationPrincipal AuthUser authUser, @PathVariable String id) {
        return shopService.buy(authUser.id(), id);
    }
}
