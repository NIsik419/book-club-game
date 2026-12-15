package com.bookclub.game.card;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.card.CardDtos.CardView;
import com.bookclub.game.card.CardDtos.CollectionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/cards")
@RequiredArgsConstructor
public class CardController {

    private final CardService cardService;

    /** 도감: 부원별 카드 5장씩, 안 가진 카드는 잠긴 칸 */
    @GetMapping
    public CollectionResponse collection(@AuthenticationPrincipal AuthUser authUser) {
        return cardService.collection(authUser.id());
    }

    /** 아직 획득 연출을 안 본 카드 */
    @GetMapping("/pending")
    public List<CardView> pending(@AuthenticationPrincipal AuthUser authUser) {
        return cardService.pending(authUser.id());
    }

    @PostMapping("/{code}/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void seen(@AuthenticationPrincipal AuthUser authUser, @PathVariable String code) {
        cardService.markSeen(authUser.id(), code);
    }
}
