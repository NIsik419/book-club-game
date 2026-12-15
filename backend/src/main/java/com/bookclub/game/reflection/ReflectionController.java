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
