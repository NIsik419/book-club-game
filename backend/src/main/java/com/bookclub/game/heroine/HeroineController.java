package com.bookclub.game.heroine;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.heroine.HeroineDtos.HeroineDetailResponse;
import com.bookclub.game.heroine.HeroineDtos.HeroineStateResponse;
import com.bookclub.game.heroine.HeroineDtos.SetMainRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/heroines")
@RequiredArgsConstructor
public class HeroineController {

    private final HeroineService heroineService;

    /** 부원 명부 + 부원 탭. 로비 책장 반짝임은 nearUnlock 하나라도 true 인지로 판단 */
    @GetMapping
    public List<HeroineStateResponse> list(@AuthenticationPrincipal AuthUser authUser) {
        return heroineService.states(authUser.id());
    }

    @GetMapping("/{code}")
    public HeroineDetailResponse detail(@AuthenticationPrincipal AuthUser authUser, @PathVariable String code) {
        return heroineService.detail(authUser.id(), code);
    }

    @PutMapping("/main")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setMain(@AuthenticationPrincipal AuthUser authUser, @RequestBody SetMainRequest request) {
        heroineService.setMain(authUser.id(), request.code());
    }

    @PostMapping("/{code}/first-meet-seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void firstMeetSeen(@AuthenticationPrincipal AuthUser authUser, @PathVariable String code) {
        heroineService.markFirstMeetSeen(authUser.id(), code);
    }
}
