package com.bookclub.game.user;

/**
 * 로비 상단바 등급. 읽은 책 권수로만 정함 (임시 규칙).
 */
public final class RankPolicy {

    private RankPolicy() {
    }

    public static String rankOf(long booksRead) {
        if (booksRead >= 40) return "명예 부원";
        if (booksRead >= 20) return "책벌레";
        if (booksRead >= 10) return "열혈 부원";
        if (booksRead >= 3) return "정회원";
        return "신입";
    }
}
