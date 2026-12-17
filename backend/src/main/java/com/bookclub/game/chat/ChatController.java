package com.bookclub.game.chat;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.chat.ChatDtos.ChatMessageResponse;
import com.bookclub.game.chat.ChatDtos.SendMessageRequest;
import com.bookclub.game.chat.ChatService.PreparedChat;
import com.bookclub.game.chat.llm.LlmClient;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * 대화. 메시지 전송은 SSE 로 응답:
 * event: chunk          data: "글자 조각"
 * event: recommendation data: {추천 카드}   (메시지에 "추천"이 있을 때)
 * event: done           data: {저장된 히로인 메시지}
 * event: error          data: {"message": ...}
 * <p>
 * EventSource 는 GET 만 되니까 프론트는 fetch + ReadableStream 으로 읽음.
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private static final long SSE_TIMEOUT_MILLIS = 60_000;

    private final ChatService chatService;
    private final LlmClient llmClient;
    private final ExecutorService chatStreamExecutor;
    private final com.bookclub.game.ratelimit.LlmGuard llmGuard;

    @GetMapping("/{heroineCode}/messages")
    public List<ChatMessageResponse> history(@AuthenticationPrincipal AuthUser authUser,
                                             @PathVariable String heroineCode) {
        return chatService.history(authUser.id(), heroineCode);
    }

    @PostMapping(value = "/{heroineCode}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter send(@AuthenticationPrincipal AuthUser authUser,
                           @PathVariable String heroineCode,
                           @Valid @RequestBody SendMessageRequest request) {
        // 잠긴 히로인 등은 여기서 예외 → 일반 JSON 에러로 나감
        chatService.requireChattable(authUser.id(), heroineCode);
        llmGuard.acquire(authUser.id()); // 거절이면 메시지를 저장하기 전에 429
        PreparedChat prepared = chatService.prepare(authUser.id(), heroineCode, request.content());

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        chatStreamExecutor.execute(() -> {
            try {
                String reply = llmClient.stream(prepared.llmRequest(), chunk -> send(emitter, "chunk", chunk));
                if (prepared.wantsRecommendation()) {
                    chatService.recommend(authUser.id(), heroineCode)
                            .ifPresent(card -> send(emitter, "recommendation", card));
                }
                send(emitter, "done", chatService.complete(prepared, reply));
                emitter.complete();
            } catch (Exception e) {
                com.bookclub.game.ratelimit.RateLimitedException limited = asRateLimited(e);
                if (limited != null) {
                    // Gemini 429 는 첫 조각 전에 온다. 아직 아무것도 안 보냈으니 HTTP 429 로 끝낼 수 있음
                    log.warn("chat rejected: {}", limited.code());
                    emitter.completeWithError(limited);
                    return;
                }
                log.warn("chat stream failed", e);
                try {
                    emitter.send(SseEmitter.event().name("error").data(Map.of("message", "답장을 못 받았어요. 다시 보내 줄래?")));
                } catch (IOException | IllegalStateException ignored) {
                    // 클라이언트가 이미 끊김
                }
                emitter.complete();
            }
        });
        return emitter;
    }

    private static com.bookclub.game.ratelimit.RateLimitedException asRateLimited(Exception e) {
        if (e instanceof com.bookclub.game.ratelimit.RateLimitedException r) return r;
        if (e instanceof com.bookclub.game.chat.llm.LlmException l && l.status() == 429) {
            return com.bookclub.game.ratelimit.RateLimitedException.llmBusy(l.retryAfterSec());
        }
        return null;
    }

    private static void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data));
        } catch (IOException e) {
            throw new IllegalStateException("SSE 전송 실패 (클라이언트 끊김)", e);
        }
    }
}
