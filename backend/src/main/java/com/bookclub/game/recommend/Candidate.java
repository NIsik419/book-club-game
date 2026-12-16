package com.bookclub.game.recommend;

/**
 * 추천 후보 한 권 (점수 매기기 전).
 *
 * @param loanRank   정보나루 인기대출 순위(GENRE_POOL·POPULAR). 없으면 null
 * @param sourceRank 그 출처 목록 안에서의 순서(0부터). 마니아 추천·카카오 검색은 앞쪽일수록 연관이 높다
 * @param seedTitle  MANIA 일 때 기준이 된 유저의 책 제목 (추천 이유 문구용)
 */
public record Candidate(String isbn13, String title, String author, String publisher, String pubYear,
                        String genreCode, CandidateSource source, Integer loanRank, int sourceRank,
                        String seedTitle) {

    public Candidate withSource(CandidateSource s) {
        return new Candidate(isbn13, title, author, publisher, pubYear, genreCode, s, loanRank, sourceRank, seedTitle);
    }
}
