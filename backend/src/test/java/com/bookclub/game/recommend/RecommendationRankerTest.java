package com.bookclub.game.recommend;

import com.bookclub.game.recommend.RecommendationRanker.Scored;
import com.bookclub.game.recommend.RecommendationRanker.UserTaste;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class RecommendationRankerTest {

    private static Candidate pool(String isbn, String title, String author, int rank) {
        return new Candidate(isbn, title, author, "출판사", "2018", "MYSTERY", CandidateSource.GENRE_POOL, rank, 0, null);
    }

    private static Candidate mania(String isbn, String title, String author, int order) {
        return new Candidate(isbn, title, author, "출판사", "2025", "MYSTERY", CandidateSource.MANIA, null, order, "점과 선");
    }

    private static Candidate kw(String isbn, String author) {
        return new Candidate(isbn, isbn, author, null, "2020", "MYSTERY", CandidateSource.KEYWORD, null, 0, null);
    }

    /** 장르 풀 1~100위, 저자는 다 다르게 */
    private static List<Candidate> hundred() {
        return IntStream.rangeClosed(1, 100).mapToObj(i -> pool("isbn" + i, "책" + i + " 이야기", "작가" + i, i)).toList();
    }

    @Test
    void 상위_10퍼센트는_메가_베스트라_빠진다() {
        List<Scored> ranked = RecommendationRanker.rank(hundred(), "MYSTERY", 2026, UserTaste.empty(), Set.of());
        Set<String> isbns = new HashSet<>();
        ranked.forEach(s -> isbns.add(s.candidate().isbn13()));
        assertThat(isbns).doesNotContain("isbn1", "isbn5", "isbn10").contains("isbn12", "isbn50");
    }

    @Test
    void 중간_순위가_최상위권보다_점수가_높다() {
        List<Scored> ranked = RecommendationRanker.rank(hundred(), "MYSTERY", 2026, UserTaste.empty(), Set.of());
        double mid = ranked.stream().filter(s -> s.candidate().isbn13().equals("isbn45")).findFirst().orElseThrow().score();
        double nearTop = ranked.stream().filter(s -> s.candidate().isbn13().equals("isbn12")).findFirst().orElseThrow().score();
        double bottom = ranked.stream().filter(s -> s.candidate().isbn13().equals("isbn100")).findFirst().orElseThrow().score();
        assertThat(mid).isGreaterThan(nearTop).isGreaterThan(bottom);
    }

    @Test
    void 마니아_추천이_장르_풀보다_앞선다() {
        List<Candidate> c = new ArrayList<>(hundred());
        c.add(mania("m1", "잘린 머리처럼 불길한 것", "미쓰다 신조", 0));
        List<Scored> ranked = RecommendationRanker.rank(c, "MYSTERY", 2026, UserTaste.empty(), Set.of());
        assertThat(ranked.get(0).candidate().isbn13()).isEqualTo("m1");
    }

    @Test
    void 서재에_있거나_인기_칸_책은_빠진다() {
        List<Candidate> c = new ArrayList<>(hundred());
        c.add(new Candidate("pop", "인기책", "누구", null, "2026", "MYSTERY", CandidateSource.POPULAR, 1, 0, null));
        List<Scored> ranked = RecommendationRanker.rank(c, "MYSTERY", 2026, UserTaste.empty(), Set.of("isbn45"));
        assertThat(ranked).noneMatch(s -> s.candidate().isbn13().equals("isbn45") || s.candidate().isbn13().equals("pop"));
    }

    @Test
    void 같은_작가와_같은_시리즈는_한_권만() {
        List<Candidate> c = List.of(
                mania("a1", "괴물 1", "히가시노 게이고", 0),
                mania("a2", "용의자 X의 헌신", "히가시노 게이고 (지은이)", 1),
                mania("s1", "탐정 시리즈 1권", "작가A", 2),
                mania("s2", "탐정 시리즈 2권", "작가B", 3),
                mania("x", "다른 책", "작가C", 4));
        List<Scored> picked = RecommendationRanker.pick(c, "MYSTERY", 5, 2026, UserTaste.empty(), new HashSet<>(),
                new HashSet<>(), new Random(1));
        List<String> isbns = picked.stream().map(s -> s.candidate().isbn13()).toList();
        assertThat(isbns).hasSize(3).contains("a1", "s1", "x");
    }

    @Test
    void 다른_칸에서_쓴_작가는_건너뛴다() {
        Set<String> used = new HashSet<>(Set.of("미쓰다신조"));
        List<Scored> picked = RecommendationRanker.pick(List.of(mania("m1", "책", "미쓰다 신조", 0), mania("m2", "책2", "다른작가", 1)),
                "MYSTERY", 2, 2026, UserTaste.empty(), new HashSet<>(), used, new Random(1));
        assertThat(picked).extracting(s -> s.candidate().isbn13()).containsExactly("m2");
        assertThat(used).contains("다른작가");
    }

    @Test
    void 좋게_본_작가는_올리고_싫어한_작가는_내린다() {
        List<Candidate> c = List.of(kw("liked", "좋은작가"), kw("plain", "보통작가"), kw("disliked", "싫은작가"));
        UserTaste taste = new UserTaste(Set.of("좋은작가"), Set.of("싫은작가"));
        List<Scored> ranked = RecommendationRanker.rank(c, "MYSTERY", 2026, taste, Set.of());
        assertThat(ranked).extracting(s -> s.candidate().isbn13()).containsExactly("liked", "plain", "disliked");
    }

    @Test
    void 문학은_신간_가산이_없다() {
        Candidate oldBook = new Candidate("o", "오래된 고전", "가", null, "1950", "LITERATURE", CandidateSource.KEYWORD, null, 0, null);
        Candidate newBook = new Candidate("n", "새 소설", "나", null, "2026", "LITERATURE", CandidateSource.KEYWORD, null, 0, null);
        List<Scored> lit = RecommendationRanker.rank(List.of(oldBook, newBook), "LITERATURE", 2026, UserTaste.empty(), Set.of());
        assertThat(lit.get(0).score()).isEqualTo(lit.get(1).score());
        Candidate oldSf = new Candidate("o", "오래된 SF", "가", null, "1950", "SF_FANTASY", CandidateSource.KEYWORD, null, 0, null);
        Candidate newSf = new Candidate("n", "새 SF", "나", null, "2026", "SF_FANTASY", CandidateSource.KEYWORD, null, 0, null);
        List<Scored> sf = RecommendationRanker.rank(List.of(oldSf, newSf), "SF_FANTASY", 2026, UserTaste.empty(), Set.of());
        assertThat(sf.get(0).candidate().isbn13()).isEqualTo("n");
    }

    @Test
    void 여러_출처에서_나온_책은_합쳐지고_품질_가산() {
        List<Candidate> c = new ArrayList<>(hundred());
        c.add(mania("isbn40", "책40 이야기", "작가40", 0));
        List<Scored> ranked = RecommendationRanker.rank(c, "MYSTERY", 2026, UserTaste.empty(), Set.of());
        assertThat(ranked.stream().filter(s -> s.candidate().isbn13().equals("isbn40")).count()).isEqualTo(1);
        Scored merged = ranked.stream().filter(s -> s.candidate().isbn13().equals("isbn40")).findFirst().orElseThrow();
        assertThat(merged.candidate().source()).isEqualTo(CandidateSource.MANIA);
        assertThat(merged.quality()).isEqualTo(1.0);
        assertThat(merged.niche()).isEqualTo(1.0); // 장르 풀 순위도 살아 있음
    }

    @Test
    void 뽑기는_무작위라도_상위_10권_안에서() {
        List<Scored> ranked = RecommendationRanker.rank(hundred(), "MYSTERY", 2026, UserTaste.empty(), Set.of());
        Set<String> top10 = new HashSet<>();
        ranked.subList(0, 10).forEach(s -> top10.add(s.candidate().isbn13()));
        for (int seed = 0; seed < 30; seed++) {
            List<Scored> p = RecommendationRanker.pick(hundred(), "MYSTERY", 1, 2026, UserTaste.empty(), new HashSet<>(),
                    new HashSet<>(), new Random(seed));
            assertThat(top10).contains(p.get(0).candidate().isbn13());
        }
    }

    @Test
    void 작가_이름_정리() {
        assertThat(RecommendationRanker.authorKey("히가시노 게이고 (지은이), 양윤옥 (옮긴이)")).isEqualTo("히가시노게이고");
        assertThat(RecommendationRanker.authorKey("김초엽 지음")).isEqualTo("김초엽");
        assertThat(RecommendationRanker.authorKey("  ")).isNull();
        assertThat(RecommendationRanker.seriesKey("귀멸의 칼날 3")).isEqualTo(RecommendationRanker.seriesKey("귀멸의 칼날 12권"));
        assertThat(RecommendationRanker.seriesKey("삼체 (3부)")).isEqualTo("삼체");
    }
}
