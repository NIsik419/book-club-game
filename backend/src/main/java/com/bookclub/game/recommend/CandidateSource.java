package com.bookclub.game.recommend;

/** 추천 후보가 어디서 왔는지. 점수(taste·quality)와 추천 이유 문구가 이걸로 갈린다 */
public enum CandidateSource {
    /** 정보나루 마니아 추천: 유저가 좋게 본(4점 이상) 그 장르 책을 같이 빌린 사람들의 책 */
    MANIA,
    /** 정보나루 그 장르(KDC) 1년 인기대출 1~300위. 상위권은 빼고 중간 순위를 높게 친다 */
    GENRE_POOL,
    /** 카카오 장르 검색어 검색. 정보나루가 안 되거나 후보가 모자랄 때 */
    KEYWORD,
    /** 정보나루 최근 30일 인기대출. "요즘 인기" 칸 전용이고 취향 점수 후보에는 안 섞인다 */
    POPULAR
}
