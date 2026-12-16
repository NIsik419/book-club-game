package com.bookclub.game.reading;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.reading.ReadingLogDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 읽을 책(아직 안 끝낸 책)에 "오늘 읽었어" 기록 */
@RestController
@RequestMapping("/api/books/me/{userBookId}/logs")
@RequiredArgsConstructor
public class ReadingLogController {

    private final ReadingLogService service;

    @PostMapping
    public ReadingLogResponse log(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long userBookId,
                                  @Valid @RequestBody(required = false) ReadingLogRequest request) {
        return service.log(authUser.id(), userBookId, request == null ? null : request.memo());
    }

    @GetMapping
    public ReadingLogSummary summary(@AuthenticationPrincipal AuthUser authUser, @PathVariable Long userBookId) {
        return service.summary(authUser.id(), userBookId);
    }
}
