package com.bookclub.game.user;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.book.UserBookRepository;
import com.bookclub.game.book.UserBookStatus;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.heroine.UserHeroineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

    private final UserRepository userRepository;
    private final UserBookRepository userBookRepository;
    private final UserHeroineRepository userHeroineRepository;

    @GetMapping
    @Transactional(readOnly = true)
    public MeResponse me(@AuthenticationPrincipal AuthUser authUser) {
        return toResponse(load(authUser));
    }

    @PatchMapping("/progress")
    @Transactional
    public MeResponse updateProgress(@AuthenticationPrincipal AuthUser authUser, @RequestBody ProgressRequest request) {
        User user = load(authUser);
        if (Boolean.TRUE.equals(request.prologueSeen())) user.markPrologueSeen();
        if (Boolean.TRUE.equals(request.tutorialDone())) user.markTutorialDone();
        return toResponse(user);
    }

    @PatchMapping("/nickname")
    @Transactional
    public MeResponse updateNickname(@AuthenticationPrincipal AuthUser authUser, @RequestBody NicknameRequest request) {
        String trimmed = request == null || request.nickname() == null ? "" : request.nickname().trim();
        if (trimmed.length() < 2 || trimmed.length() > 12) {
            throw ApiException.badRequest("INVALID_NICKNAME", "닉네임은 2~12자로 적어 줘요.");
        }
        User user = load(authUser);
        user.updateNickname(trimmed);
        return toResponse(user);
    }

    private User load(AuthUser authUser) {
        return userRepository.findById(authUser.id())
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "사용자를 찾을 수 없어요."));
    }

    private MeResponse toResponse(User user) {
        long booksRead = userBookRepository.countByUserIdAndStatus(user.getId(), UserBookStatus.READ);
        String mainCode = userHeroineRepository.findByUserIdAndMainTrue(user.getId())
                .map(uh -> uh.getHeroine().getCode())
                .orElse(null);
        return new MeResponse(user.getId(), user.getEmail(), user.getNickname(), RankPolicy.rankOf(booksRead),
                booksRead, user.isPrologueSeen(), user.isTutorialDone(), mainCode, user.getBookmarks());
    }
}
