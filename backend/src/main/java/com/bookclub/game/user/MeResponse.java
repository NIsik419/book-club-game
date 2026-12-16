package com.bookclub.game.user;

public record MeResponse(
        Long id,
        String email,
        String nickname,
        String rank,
        long booksRead,
        boolean prologueSeen,
        boolean tutorialDone,
        String mainHeroineCode,
        int bookmarks
) {
}
