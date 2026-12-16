package com.bookclub.game.recommend;

import java.util.*;

/**
 * 한 장르의 후보에 점수를 매기고 n권을 뽑는다 (네트워크·DB 없음, 단위 테스트 대상).
 * <pre>
 * S = 0.35 taste + 0.25 quality + 0.20 niche + 0.10 user + 0.10 fresh
 * </pre>
 * 설계 문서의 알라딘 기준 공식을 정보나루 데이터에 맞춰 옮김:
 * <ul>
 *   <li>taste: 출처로 정함. 마니아 추천(유저가 좋게 본 책 기준) 1.0, 장르 인기대출 풀 0.7, 카카오 검색 0.5</li>
 *   <li>quality: 리뷰 점수가 없어서, 마니아 추천·카카오 검색은 목록 앞쪽일수록 높게, 장르 풀은 0.6.
 *       여러 출처에서 동시에 나온 책은 +0.15</li>
 *   <li>niche: 장르 풀 안 대출 순위 백분위. 20~70% 구간이 1.0, 맨 위·맨 아래로 갈수록 낮음. 순위 모르면 0.7</li>
 *   <li>user: 유저가 4점 이상 준 책의 작가면 1.0, 2점 이하 준 작가면 0, 그 외 0.5</li>
 *   <li>fresh: 출간 2년 안 1.0, 그 뒤 해마다 -0.1 (최저 0.3). 문학·고전은 이 항목 대신 taste 에 0.10</li>
 * </ul>
 * 걸러내기: 서재에 있는 책, "메가 베스트"(최근 인기 목록에 있거나 장르 풀 대출 순위 상위 10%), 같은 작가 두 번째 책, 같은 시리즈 두 번째 권.
 * 뽑기: 점수 상위 10권 안에서 점수 비례 확률로 뽑아서 매번 같은 책만 나오지 않게 한다.
 */
public final class RecommendationRanker {

    static final double W_TASTE = 0.35, W_QUALITY = 0.25, W_NICHE = 0.20, W_USER = 0.10, W_FRESH = 0.10;
    static final double MEGA_TOP_RATIO = 0.10;
    static final int PICK_FROM_TOP = 10;

    private RecommendationRanker() {
    }

    /** 유저 기록에서 뽑은 값 */
    public record UserTaste(Set<String> likedAuthors, Set<String> dislikedAuthors) {
        public static UserTaste empty() {
            return new UserTaste(Set.of(), Set.of());
        }
    }

    public record Scored(Candidate candidate, double score, double taste, double quality, double niche,
                         double user, double fresh) {
    }

    /**
     * @param excludeIsbns 서재에 있는 책 + 최근 인기(메가 베스트) + 이미 다른 칸에 뽑힌 책
     * @param usedAuthors  다른 장르 칸에서 이미 뽑힌 작가 (같은 작가 한 번만). 뽑은 작가가 여기 더해짐
     */
    public static List<Scored> pick(List<Candidate> candidates, String genreCode, int n, int currentYear,
                                    UserTaste taste, Set<String> excludeIsbns, Set<String> usedAuthors,
                                    Random random) {
        if (n <= 0) return List.of();
        List<Scored> ranked = rank(candidates, genreCode, currentYear, taste, excludeIsbns);
        List<Scored> picked = new ArrayList<>();
        Set<String> seriesUsed = new HashSet<>();
        // 작가·시리즈 중복을 뺀 뒤 상위 10권 안에서 확률 뽑기
        List<Scored> pool = new ArrayList<>();
        for (Scored s : ranked) {
            String author = authorKey(s.candidate().author());
            String series = seriesKey(s.candidate().title());
            if (author != null && usedAuthors.contains(author)) continue;
            if (seriesUsed.contains(series)) continue;
            // 풀 안에서도 같은 작가·시리즈는 첫 번째(점수 높은)만
            if (pool.stream().anyMatch(p -> Objects.equals(authorKey(p.candidate().author()), author) && author != null
                    || seriesKey(p.candidate().title()).equals(series))) continue;
            pool.add(s);
        }
        while (picked.size() < n && !pool.isEmpty()) {
            List<Scored> top = pool.subList(0, Math.min(PICK_FROM_TOP, pool.size()));
            Scored chosen = weightedPick(top, random);
            picked.add(chosen);
            pool.remove(chosen);
            String author = authorKey(chosen.candidate().author());
            if (author != null) usedAuthors.add(author);
            seriesUsed.add(seriesKey(chosen.candidate().title()));
        }
        picked.sort(Comparator.comparingDouble(Scored::score).reversed());
        return picked;
    }

    /** 걸러낸 뒤 점수 높은 순 (뽑기 전). 같은 책이 여러 출처에서 오면 하나로 합친다 */
    public static List<Scored> rank(List<Candidate> candidates, String genreCode, int currentYear,
                                    UserTaste taste, Set<String> excludeIsbns) {
        Map<String, List<Candidate>> byIsbn = new LinkedHashMap<>();
        for (Candidate c : candidates) {
            if (c.isbn13() == null || c.isbn13().isBlank()) continue;
            if (excludeIsbns.contains(c.isbn13())) continue;
            if (c.source() == CandidateSource.POPULAR) continue; // 인기 칸 전용
            byIsbn.computeIfAbsent(c.isbn13(), k -> new ArrayList<>()).add(c);
        }

        // 장르 풀 대출 순위 백분위 (순위 있는 책끼리)
        List<Integer> ranks = byIsbn.values().stream()
                .map(RecommendationRanker::bestLoanRank)
                .filter(Objects::nonNull)
                .sorted()
                .toList();

        boolean classic = "LITERATURE".equals(genreCode);
        List<Scored> result = new ArrayList<>();
        for (List<Candidate> group : byIsbn.values()) {
            Candidate main = group.stream().max(Comparator.comparingDouble(RecommendationRanker::tasteOf)).orElseThrow();
            Integer loanRank = bestLoanRank(group);
            Double pct = percentile(ranks, loanRank);
            if (pct != null && ranks.size() >= 10 && pct < MEGA_TOP_RATIO) continue; // 메가 베스트

            double t = tasteOf(main);
            double q = Math.min(1.0, group.stream().mapToDouble(RecommendationRanker::qualityOf).max().orElse(0.5)
                    + 0.15 * (distinctSources(group) - 1));
            double ni = pct == null ? 0.7 : niche(pct);
            double u = userScore(main.author(), taste);
            double f = fresh(main.pubYear(), currentYear);
            double s = classic
                    ? (W_TASTE + W_FRESH) * t + W_QUALITY * q + W_NICHE * ni + W_USER * u
                    : W_TASTE * t + W_QUALITY * q + W_NICHE * ni + W_USER * u + W_FRESH * f;
            Candidate merged = main.source() == CandidateSource.MANIA || loanRank == null ? main
                    : new Candidate(main.isbn13(), main.title(), main.author(), main.publisher(), main.pubYear(),
                    main.genreCode(), main.source(), loanRank, main.sourceRank(), main.seedTitle());
            result.add(new Scored(merged, s, t, q, ni, u, f));
        }
        result.sort(Comparator.comparingDouble(Scored::score).reversed());
        return result;
    }

    static double tasteOf(Candidate c) {
        return switch (c.source()) {
            case MANIA -> 1.0;
            case GENRE_POOL -> 0.7;
            case KEYWORD -> 0.5;
            case POPULAR -> 0.3;
        };
    }

    static double qualityOf(Candidate c) {
        return switch (c.source()) {
            case MANIA -> Math.max(0.5, 1.0 - 0.04 * c.sourceRank());
            case KEYWORD -> Math.max(0.4, 0.9 - 0.04 * c.sourceRank());
            case GENRE_POOL, POPULAR -> 0.6;
        };
    }

    /** 백분위 p(0 = 1위, 1 = 꼴찌) → 0.3~1.0. 20~70% 가 1.0 */
    static double niche(double p) {
        if (p < 0.2) return 0.3 + 0.7 * (p / 0.2);
        if (p <= 0.7) return 1.0;
        return 1.0 - 0.6 * ((p - 0.7) / 0.3);
    }

    static double fresh(String pubYear, int currentYear) {
        Integer year = parseYear(pubYear);
        if (year == null) return 0.5;
        int age = currentYear - year;
        if (age <= 2) return 1.0;
        return Math.max(0.3, 1.0 - 0.1 * (age - 2));
    }

    static double userScore(String author, UserTaste taste) {
        String key = authorKey(author);
        if (key == null) return 0.5;
        if (taste.dislikedAuthors().contains(key)) return 0.0;
        if (taste.likedAuthors().contains(key)) return 1.0;
        return 0.5;
    }

    /** "홍길동 (지은이), 김철수 (옮긴이)" / "홍길동 지음" → "홍길동" (첫 저자, 공백 제거) */
    public static String authorKey(String author) {
        if (author == null) return null;
        String first = author.split("[,;/|]")[0];
        first = first.replaceAll("\\(.*?\\)", "").replaceAll("\\[.*?\\]", "")
                .replaceAll("(지은이|지음|글|저|엮음|편저|그림|옮김|옮긴이)$", "").replaceAll("\\s+", "");
        first = first.replaceAll("(지은이|지음|글|저|엮음|편저|그림|옮김|옮긴이)$", "");
        return first.isEmpty() ? null : first;
    }

    /** "해리 포터와 비밀의 방 2", "귀멸의 칼날 3권", "삼체 (1부)" → 시리즈 묶음 키 */
    static String seriesKey(String title) {
        if (title == null) return "";
        String t = title.replaceAll("\\(.*?\\)|\\[.*?\\]", " ");
        t = t.split("[:=\\-–]")[0];
        t = t.replaceAll("(제?\\s*\\d+\\s*(권|부|편|화)?|[IVX]+)\\s*$", "");
        return t.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    static Integer parseYear(String s) {
        if (s == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(19|20)\\d{2}").matcher(s);
        return m.find() ? Integer.valueOf(m.group()) : null;
    }

    private static Integer bestLoanRank(List<Candidate> group) {
        return group.stream().map(Candidate::loanRank).filter(Objects::nonNull).min(Integer::compare).orElse(null);
    }

    private static Double percentile(List<Integer> sortedRanks, Integer rank) {
        if (rank == null || sortedRanks.isEmpty()) return null;
        if (sortedRanks.size() == 1) return 0.5;
        int idx = Collections.binarySearch(sortedRanks, rank);
        if (idx < 0) idx = -idx - 1;
        return (double) idx / (sortedRanks.size() - 1);
    }

    private static long distinctSources(List<Candidate> group) {
        return group.stream().map(Candidate::source).distinct().count();
    }

    private static Scored weightedPick(List<Scored> top, Random random) {
        double total = top.stream().mapToDouble(s -> Math.max(0.01, s.score())).sum();
        double r = random.nextDouble() * total;
        for (Scored s : top) {
            r -= Math.max(0.01, s.score());
            if (r <= 0) return s;
        }
        return top.get(top.size() - 1);
    }
}
