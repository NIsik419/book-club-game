package com.bookclub.game.auth;

/** JWT에서 꺼낸 로그인 사용자. 컨트롤러에서 @AuthenticationPrincipal 로 받음 */
public record AuthUser(Long id, String email) {
}
