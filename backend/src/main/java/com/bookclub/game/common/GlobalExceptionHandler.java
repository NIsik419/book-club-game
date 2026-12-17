package com.bookclub.game.common;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException e) {
        return ResponseEntity.status(e.getStatus()).body(new ErrorResponse(e.getCode(), e.getMessage()));
    }

    /** 호출 제한. SSE 엔드포인트에서도 JSON 으로 나가게 Content-Type 을 못 박는다 */
    @ExceptionHandler(com.bookclub.game.ratelimit.RateLimitedException.class)
    public ResponseEntity<com.bookclub.game.ratelimit.RateLimitResponse> handleRateLimited(
            com.bookclub.game.ratelimit.RateLimitedException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .header("Retry-After", String.valueOf(e.retryAfterSec()))
                .body(new com.bookclub.game.ratelimit.RateLimitResponse(e.code(), e.retryAfterSec(), e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .orElse("입력값을 확인해 주세요.");
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_INPUT", message));
    }

    /** 외부 도서 API(카카오·정보나루) 실패. 메시지에 키/URL 이 없는 BookApiException 만 다룸 */
    @ExceptionHandler(com.bookclub.game.book.client.BookApiException.class)
    public ResponseEntity<ErrorResponse> handleBookApi(com.bookclub.game.book.client.BookApiException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ErrorResponse("BOOK_API_FAILED", "책 정보를 불러오지 못했어요. 잠시 뒤 다시 시도해 주세요."));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ErrorResponse("BAD_CREDENTIALS", "이메일 또는 비밀번호가 맞지 않아요."));
    }
}
