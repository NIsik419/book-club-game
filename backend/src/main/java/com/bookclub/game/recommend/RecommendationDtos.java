package com.bookclub.game.recommend;

import java.util.List;

public final class RecommendationDtos {

    private RecommendationDtos() {
    }

    /**
     * @param slot   TASTE(취향 칸) | POPULAR("요즘 인기" 칸)
     * @param reason 화면에 한 줄로 보여 줄 추천 이유
     * @param recommendedBy 추천하는 부원 코드. 그 장르 부원이 아직 잠겨 있으면 부장(seoha)
     */
    public record RecommendedBook(String isbn13, String title, String author, String publisher, String coverUrl,
                                  String genreCode, String genreName, String recommendedBy, String slot,
                                  String reason) {
    }

    public record RecommendationResponse(List<RecommendedBook> books, int popularCount) {
    }
}
