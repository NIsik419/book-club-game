package com.bookclub.game.reflection;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.reflection.ReflectionDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ReflectionController {

    private final ReflectionService reflectionService;

    @PostMapping("/user-books/{userBookId}/reflection")
    @ResponseStatus(HttpStatus.CREATED)
    public ReflectionResponse write(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long userBookId,
                                    @Valid @RequestBody WriteRequest request) {
        return reflectionService.write(authUser.id(), userBookId, request.text());
    }

    /** 독후감 없이 넘어가기: LLM 안 부르고 "그 책 어땠어?" + 선택지 3개, 호감도는 기본 점수만 */
    @PostMapping("/user-books/{userBookId}/reflection/skip")
    @ResponseStatus(HttpStatus.CREATED)
    public ReflectionResponse skip(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long userBookId) {
        return reflectionService.skip(authUser.id(), userBookId);
    }

    @GetMapping("/user-books/{userBookId}/reflection")
    public ReflectionDetailResponse get(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long userBookId) {
        return reflectionService.get(authUser.id(), userBookId);
    }

    @PostMapping("/reflections/{id}/choice")
    public ChooseResponse choose(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long id,
                                 @RequestBody ChooseRequest request) {
        return reflectionService.choose(authUser.id(), id, request.choiceId());
    }
}
