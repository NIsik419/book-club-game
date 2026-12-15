package com.bookclub.game.genre;

public record GenreScoreResponse(
        String code,
        String name,
        String color,
        int score,
        int threshold,
        double progress,
        boolean nearUnlock
) {
}
