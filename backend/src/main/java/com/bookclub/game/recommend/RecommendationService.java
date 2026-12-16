package com.bookclub.game.recommend;

import com.bookclub.game.book.UserBook;
import com.bookclub.game.book.UserBookRepository;
import com.bookclub.game.book.UserBookStatus;
import com.bookclub.game.book.client.BookApiException;
import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.book.client.BookSearchClient;
import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import com.bookclub.game.book.library.PopularRecommendPolicy;
import com.bookclub.game.chat.ChatDtos.RecommendationCard;
import com.bookclub.game.genre.Genre;
import com.bookclub.game.genre.GenreMapper;
import com.bookclub.game.genre.GenreRepository;
import com.bookclub.game.genre.KdcGenreMapper;
import com.bookclub.game.genre.KeywordGenreClassifier;
import com.bookclub.game.genre.UserGenreScore;
import com.bookclub.game.genre.UserGenreScoreRepository;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import com.bookclub.game.recommend.RecommendationDtos.RecommendationResponse;
import com.bookclub.game.recommend.RecommendationDtos.RecommendedBook;
import com.bookclub.game.recommend.RecommendationRanker.Scored;
import com.bookclub.game.recommend.RecommendationRanker.UserTaste;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 책 추천 (LLM 없음, API + 알고리즘).
 * <p>
 * 10권 = "요즘 인기" 2~3칸(정보나루 최근 30일 인기대출) + 취향 칸 7~8칸.
 * 취향 칸은 장르 점수 비율로 장르마다 나누고({@link SlotAllocator}), 장르마다 후보를 모아 {@link RecommendationRanker} 로 뽑는다.
 * 인기 칸 책은 취향 후보에서 빼서 베스트셀러가 취향 쪽에 섞이지 않게 한다.
 * <p>
 * 장르별 후보:
 * <ol>
 *   <li>마니아 추천: 그 장르에서 유저가 4점 이상 준 책(최근 5권)을 기준으로 정보나루 recommandList(type=mania)</li>
 *   <li>장르 풀: 정보나루 그 장르 KDC 의 1년 인기대출 1~300위 (상위 10%는 메가 베스트로 빠짐)</li>
 *   <li>카카오 장르 검색어 검색 (정보나루가 안 되거나 후보가 모자랄 때도 이게 있어서 추천이 비지 않음)</li>
 * </ol>
 * 정보나루 호출은 전부 실패해도 괜찮다: 경고 로그만 남고 카카오 검색으로 채운다. 목록은 메모리에 하루쯤 캐시한다.
 */
@Slf4j
@Service
public class RecommendationService {

    static final int TOTAL = 10;
    static final String HEAD_HEROINE = "seoha";
    private static final int POOL_PAGES = 3;
    private static final int POOL_PAGE_SIZE = 100;

    /** 장르 → 장르 풀을 가져올 KDC 대분류. 받은 책은 class_no 로 다시 장르를 가른다 */
    static final Map<String, List<String>> POOL_KDCS = Map.of(
            "LITERATURE", List.of("8"),
            "MYSTERY", List.of("8"),
            "SF_FANTASY", List.of("8"),
            "ESSAY_POETRY", List.of("8"),
            "SUBCULTURE", List.of("6", "8"),
            "HUMANITIES_SCIENCE", List.of("4", "1"),
            "HISTORY_ART", List.of("9", "6"),
            "BUSINESS_SELFHELP", List.of("3"));

    private final LibraryClient libraryClient;
    private final BookSearchClient bookClient;
    private final GenreRepository genreRepository;
    private final GenreMapper genreMapper;
    private final UserGenreScoreRepository scoreRepository;
    private final UserBookRepository userBookRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final PopularRecommendPolicy popularPolicy;
    private final int popularMin;
    private final int popularMax;
    private final Clock clock;

    private final TtlCache<String, List<LibraryBook>> recentPopularCache = new TtlCache<>(Duration.ofHours(6), 50);
    private final TtlCache<String, List<LibraryBook>> genrePoolCache = new TtlCache<>(Duration.ofHours(24), 50);
    private final TtlCache<String, List<LibraryBook>> maniaCache = new TtlCache<>(Duration.ofHours(24), 2000);
    private final TtlCache<String, List<BookInfo>> keywordCache = new TtlCache<>(Duration.ofHours(24), 50);
    private final TtlCache<String, Optional<BookInfo>> lookupCache = new TtlCache<>(Duration.ofHours(24), 5000);

    public RecommendationService(LibraryClient libraryClient, BookSearchClient bookClient,
                                 GenreRepository genreRepository, GenreMapper genreMapper,
                                 UserGenreScoreRepository scoreRepository, UserBookRepository userBookRepository,
                                 UserHeroineRepository userHeroineRepository, PopularRecommendPolicy popularPolicy,
                                 @Value("${recommend.popular-slots-min:2}") int popularMin,
                                 @Value("${recommend.popular-slots-max:3}") int popularMax) {
        this.libraryClient = libraryClient;
        this.bookClient = bookClient;
        this.genreRepository = genreRepository;
        this.genreMapper = genreMapper;
        this.scoreRepository = scoreRepository;
        this.userBookRepository = userBookRepository;
        this.userHeroineRepository = userHeroineRepository;
        this.popularPolicy = popularPolicy;
        this.popularMin = Math.max(0, Math.min(popularMin, TOTAL));
        this.popularMax = Math.max(this.popularMin, Math.min(popularMax, TOTAL));
        this.clock = Clock.systemDefaultZone();
    }

    // ---- 10권 ----

    @Transactional(readOnly = true)
    public RecommendationResponse recommend(Long userId) {
        return recommend(userId, ThreadLocalRandom.current());
    }

    @Transactional(readOnly = true)
    public RecommendationResponse recommend(Long userId, Random random) {
        Context ctx = context(userId);
        int popularSlots = popularMin + (popularMax > popularMin ? random.nextInt(popularMax - popularMin + 1) : 0);

        // 1) 요즘 인기 후보 (상위 장르 KDC 의 최근 30일 인기대출). 이 책들은 취향 후보에서 뺀다
        List<String> topGenres = ctx.scores.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(Map.Entry::getKey).limit(3).toList();
        List<LibraryBook> recentPopular = new ArrayList<>();
        Set<String> kdcSeen = new HashSet<>();
        for (String g : topGenres) {
            String kdc = KdcGenreMapper.popularKdcFor(g);
            if (kdc != null && kdcSeen.add(kdc)) recentPopular.addAll(recentPopular(kdc));
        }
        Set<String> megaBest = new HashSet<>();
        recentPopular.forEach(b -> megaBest.add(b.isbn13()));

        // 2) 취향 칸
        int tasteSlots = TOTAL - popularSlots;
        Map<String, Integer> slots = SlotAllocator.allocate(ctx.scores, tasteSlots);
        Set<String> exclude = new HashSet<>(ctx.shelf);
        exclude.addAll(megaBest);
        Set<String> usedAuthors = new HashSet<>();
        List<Scored> taste = new ArrayList<>();
        Map<String, List<Scored>> leftovers = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : slots.entrySet()) {
            String genre = e.getKey();
            List<Candidate> candidates = candidatesFor(genre, ctx);
            List<Scored> picked = RecommendationRanker.pick(candidates, genre, e.getValue(), year(), ctx.taste,
                    exclude, usedAuthors, random);
            picked.forEach(s -> exclude.add(s.candidate().isbn13()));
            taste.addAll(picked);
            leftovers.put(genre, RecommendationRanker.rank(candidates, genre, year(), ctx.taste, exclude));
        }
        // 어떤 장르 후보가 모자랐으면 다른 장르 남은 후보 중 점수 높은 것으로 채움
        int missing = tasteSlots - taste.size();
        if (missing > 0) {
            List<Scored> rest = leftovers.values().stream().flatMap(List::stream)
                    .filter(s -> !exclude.contains(s.candidate().isbn13()))
                    .filter(s -> !usedAuthors.contains(String.valueOf(RecommendationRanker.authorKey(s.candidate().author()))))
                    .sorted(Comparator.comparingDouble(Scored::score).reversed())
                    .toList();
            for (Scored s : rest) {
                if (missing == 0) break;
                if (!exclude.add(s.candidate().isbn13())) continue;
                String a = RecommendationRanker.authorKey(s.candidate().author());
                if (a != null && !usedAuthors.add(a)) continue;
                taste.add(s);
                missing--;
            }
        }
        taste.sort(Comparator.comparingDouble(Scored::score).reversed());

        // 3) 인기 칸: 서재·취향 칸에 없는 최근 인기 책 중 무작위
        List<LibraryBook> popularPool = new ArrayList<>(recentPopular.stream()
                .filter(b -> !ctx.shelf.contains(b.isbn13()))
                .filter(b -> taste.stream().noneMatch(s -> s.candidate().isbn13().equals(b.isbn13())))
                .collect(LinkedHashMap<String, LibraryBook>::new, (m, b) -> m.putIfAbsent(b.isbn13(), b), Map::putAll)
                .values());
        Collections.shuffle(popularPool, random);
        List<RecommendedBook> popular = new ArrayList<>();
        Set<String> popularAuthors = new HashSet<>(usedAuthors);
        for (LibraryBook b : popularPool) {
            if (popular.size() >= popularSlots) break;
            String a = RecommendationRanker.authorKey(b.author());
            if (a != null && !popularAuthors.add(a)) continue;
            popular.add(toPopular(b, ctx));
        }

        // 인기 칸이 비면 그 자리는 취향 쪽 남은 후보로 채운다 (정보나루가 꺼져 있을 때 등)
        List<RecommendedBook> tasteBooks = new ArrayList<>(taste.stream().map(s -> toTaste(s, ctx)).toList());
        int shortfall = TOTAL - tasteBooks.size() - popular.size();
        if (shortfall > 0) {
            leftovers.values().stream().flatMap(List::stream)
                    .filter(s -> exclude.add(s.candidate().isbn13()))
                    .sorted(Comparator.comparingDouble(Scored::score).reversed())
                    .limit(shortfall)
                    .forEach(s -> tasteBooks.add(toTaste(s, ctx)));
        }
        return new RecommendationResponse(interleave(tasteBooks, popular), popular.size());
    }

    /** 인기 칸을 3·6·9번째쯤에 끼움 */
    static List<RecommendedBook> interleave(List<RecommendedBook> taste, List<RecommendedBook> popular) {
        List<RecommendedBook> out = new ArrayList<>(taste);
        int pos = 2;
        for (RecommendedBook p : popular) {
            out.add(Math.min(pos, out.size()), p);
            pos += 3;
        }
        return out;
    }

    // ---- 대화 중 추천 카드 1장 (ChatService) ----

    /**
     * 히로인 담당 장르에서 한 권. 열 번 중 두세 번(recommend.popular-ratio)은 그 장르 쪽 "요즘 인기"에서.
     * 둘 다 안 되면 카카오 장르 검색 첫 결과 중 서재에 없는 책 (예전 방식).
     */
    @Transactional(readOnly = true)
    public Optional<RecommendationCard> cardForHeroine(Long userId, Heroine heroine) {
        Random random = ThreadLocalRandom.current();
        Genre genre = heroine.getGenre();
        Context ctx = context(userId);
        if (popularPolicy.usePopular(random)) {
            String kdc = KdcGenreMapper.popularKdcFor(genre.getCode());
            if (kdc != null) {
                List<LibraryBook> pop = new ArrayList<>(recentPopular(kdc).stream()
                        .filter(b -> !ctx.shelf.contains(b.isbn13())).toList());
                Collections.shuffle(pop, random);
                for (LibraryBook b : pop) {
                    Optional<BookInfo> info = lookup(b.isbn13());
                    if (info.isPresent()) return Optional.of(card(info.get(), genre, heroine.getCode()));
                }
            }
        }
        Set<String> exclude = new HashSet<>(ctx.shelf);
        List<Scored> picked = RecommendationRanker.pick(candidatesFor(genre.getCode(), ctx), genre.getCode(), 1,
                year(), ctx.taste, exclude, new HashSet<>(), random);
        if (!picked.isEmpty()) {
            Candidate c = picked.get(0).candidate();
            Optional<BookInfo> info = lookup(c.isbn13());
            return Optional.of(new RecommendationCard(c.isbn13(), c.title(), c.author(),
                    info.map(BookInfo::cover).orElse(null), genre.getName(), heroine.getCode()));
        }
        return keywordSearch(genre).stream()
                .filter(b -> !ctx.shelf.contains(b.isbn13()))
                .findFirst()
                .map(b -> card(b, genre, heroine.getCode()));
    }

    private static RecommendationCard card(BookInfo b, Genre genre, String heroineCode) {
        return new RecommendationCard(b.isbn13(), b.title(), b.author(), b.cover(), genre.getName(), heroineCode);
    }

    // ---- 후보 모으기 ----

    List<Candidate> candidatesFor(String genreCode, Context ctx) {
        List<Candidate> out = new ArrayList<>();
        Genre genre = ctx.genres.get(genreCode);

        // 1) 마니아 추천: 이 장르에서 좋게 본 책 기준
        List<UserBook> liked = ctx.read.stream()
                .filter(ub -> ub.getBook().getGenre() != null && genreCode.equals(ub.getBook().getGenre().getCode()))
                .filter(ub -> ub.getRating() != null && ub.getRating() >= 4)
                .limit(5)
                .toList();
        if (!liked.isEmpty()) {
            List<String> seeds = liked.stream().map(ub -> ub.getBook().getIsbn13()).sorted().toList();
            String seedTitle = liked.get(0).getBook().getTitle();
            List<LibraryBook> mania = safe(() -> maniaCache.get(String.join(";", seeds),
                    () -> libraryClient.recommendations(seeds, LibraryClient.RecommendType.MANIA)), "마니아 추천");
            int i = 0;
            for (LibraryBook b : mania) {
                // 마니아 추천은 같은 장르라는 보장이 없어서 분류가 확실히 다른 장르면 뺀다
                String g = classify(b);
                if (g != null && !g.equals(genreCode) && !sameLiteratureFamily(g, genreCode)) continue;
                out.add(new Candidate(b.isbn13(), b.title(), b.author(), b.publisher(), b.publicationYear(),
                        genreCode, CandidateSource.MANIA, null, i++, seedTitle));
            }
        }

        // 2) 장르 풀: 1년 인기대출 1~300위 중 이 장르로 분류되는 책
        for (String kdc : POOL_KDCS.getOrDefault(genreCode, List.of())) {
            for (LibraryBook b : genrePool(kdc)) {
                if (!genreCode.equals(classify(b))) continue;
                out.add(new Candidate(b.isbn13(), b.title(), b.author(), b.publisher(), b.publicationYear(),
                        genreCode, CandidateSource.GENRE_POOL, b.ranking(), 0, null));
            }
        }

        // 3) 카카오 장르 검색어
        if (genre != null) {
            int i = 0;
            for (BookInfo b : keywordSearch(genre)) {
                // 스텁처럼 카테고리를 주는 경우엔 장르가 다른 책을 거름. 카카오는 카테고리가 없어서 검색어를 믿음
                Optional<Genre> g = genreMapper.map(b.categoryName());
                if (g.isPresent() && !g.get().getCode().equals(genreCode)) continue;
                out.add(new Candidate(b.isbn13(), b.title(), b.author(), b.publisher(), b.pubDate(),
                        genreCode, CandidateSource.KEYWORD, null, i++, null));
            }
        }
        return out;
    }

    /** 정보나루 책 → 게임 장르. KDC 로 정하고, 소설이면 제목·분류명 키워드로 추리·SF·만화를 가름 */
    static String classify(LibraryBook b) {
        String byKdc = KdcGenreMapper.map(b.kdcNo()).orElse(null);
        if (byKdc == null) return null;
        if (!"LITERATURE".equals(byKdc)) return byKdc;
        return KeywordGenreClassifier.classify(b.title(), b.kdcName())
                .filter(k -> List.of("MYSTERY", "SF_FANTASY", "SUBCULTURE").contains(k))
                .orElse("LITERATURE");
    }

    /** 추리·SF 로 키워드가 안 잡힌 소설은 문학으로 분류되니, 마니아 추천에선 소설끼리는 같은 가족으로 봄 */
    private static boolean sameLiteratureFamily(String a, String b) {
        Set<String> fiction = Set.of("LITERATURE", "MYSTERY", "SF_FANTASY", "SUBCULTURE");
        return "LITERATURE".equals(a) && fiction.contains(b);
    }

    private List<LibraryBook> recentPopular(String kdc) {
        LocalDate today = LocalDate.now(clock);
        return safe(() -> recentPopularCache.get(kdc,
                () -> libraryClient.popularLoans(today.minusDays(30), today, kdc, 30)), "최근 인기대출");
    }

    private List<LibraryBook> genrePool(String kdc) {
        return safe(() -> genrePoolCache.get(kdc, () -> {
            LocalDate today = LocalDate.now(clock);
            List<LibraryBook> all = new ArrayList<>();
            for (int page = 1; page <= POOL_PAGES; page++) {
                List<LibraryBook> got;
                try {
                    got = libraryClient.popularLoans(today.minusYears(1), today, kdc, page, POOL_PAGE_SIZE);
                } catch (BookApiException e) {
                    if (all.isEmpty()) throw e; // 첫 쪽부터 실패면 캐시하지 않고 빈 목록
                    break;
                }
                // ranking 이 안 오면 순서로 채움
                for (int i = 0; i < got.size(); i++) {
                    LibraryBook b = got.get(i);
                    int rank = b.ranking() != null ? b.ranking() : (page - 1) * POOL_PAGE_SIZE + i + 1;
                    all.add(new LibraryBook(b.isbn13(), b.title(), b.author(), b.publisher(), b.publicationYear(),
                            b.kdcNo(), b.kdcName(), b.loanCount(), rank));
                }
                if (got.size() < POOL_PAGE_SIZE) break;
            }
            return all;
        }), "장르 인기대출");
    }

    private List<BookInfo> keywordSearch(Genre genre) {
        try {
            return keywordCache.get(genre.getCode(), () -> bookClient.searchByKeyword(genre.getSearchKeyword()));
        } catch (BookApiException e) {
            log.warn("추천 후보 카카오 검색 실패({}): {}", genre.getCode(), e.getMessage());
            return List.of();
        }
    }

    private Optional<BookInfo> lookup(String isbn13) {
        try {
            return lookupCache.get(isbn13, () -> bookClient.lookup(isbn13));
        } catch (BookApiException e) {
            return Optional.empty();
        }
    }

    private static List<LibraryBook> safe(java.util.function.Supplier<List<LibraryBook>> call, String what) {
        try {
            return call.get();
        } catch (BookApiException e) {
            // HttpLibraryClient 가 이미 경고를 남김(키·URL 없음). 여기선 빈 목록으로 계속
            log.debug("{} 건너뜀: {}", what, e.getMessage());
            return List.of();
        }
    }

    // ---- 응답 만들기 ----

    private RecommendedBook toTaste(Scored s, Context ctx) {
        Candidate c = s.candidate();
        Genre genre = ctx.genres.get(c.genreCode());
        String genreName = genre == null ? null : genre.getName();
        String reason = switch (c.source()) {
            case MANIA -> "『" + c.seedTitle() + "』 좋게 본 사람들이 같이 읽은 책";
            case GENRE_POOL -> genreName + " 쪽에서 꾸준히 읽히는 책";
            case KEYWORD, POPULAR -> genreName + " 책";
        };
        return display(c.isbn13(), c.title(), c.author(), c.publisher(), c.genreCode(), genreName,
                recommender(c.genreCode(), ctx), "TASTE", reason);
    }

    private RecommendedBook toPopular(LibraryBook b, Context ctx) {
        String g = classify(b);
        Genre genre = g == null ? null : ctx.genres.get(g);
        return display(b.isbn13(), b.title(), b.author(), b.publisher(), g, genre == null ? null : genre.getName(),
                recommender(g, ctx), "POPULAR", "요즘 도서관에서 많이 빌리는 책");
    }

    /** 표지는 카카오에서 (정보나루 이미지는 저장·재배포 금지). 카카오에 없으면 표지 없이 */
    private RecommendedBook display(String isbn, String title, String author, String publisher, String genreCode,
                                    String genreName, String by, String slot, String reason) {
        Optional<BookInfo> info = lookup(isbn);
        return new RecommendedBook(isbn,
                info.map(BookInfo::title).filter(t -> !t.isBlank()).orElse(title),
                info.map(BookInfo::author).filter(t -> !t.isBlank()).orElse(author),
                info.map(BookInfo::publisher).orElse(publisher),
                info.map(BookInfo::cover).orElse(null),
                genreCode, genreName, by, slot, reason);
    }

    private static String recommender(String genreCode, Context ctx) {
        if (genreCode == null) return HEAD_HEROINE;
        return ctx.unlockedByGenre.getOrDefault(genreCode, HEAD_HEROINE);
    }

    // ---- 유저 정보 ----

    private Context context(Long userId) {
        Map<String, Genre> genres = new LinkedHashMap<>();
        genreRepository.findAllByOrderBySortOrderAsc().forEach(g -> genres.put(g.getCode(), g));
        Map<String, Integer> scores = new LinkedHashMap<>();
        genres.keySet().forEach(g -> scores.put(g, 0));
        for (UserGenreScore s : scoreRepository.findAllByUserId(userId)) {
            scores.put(s.getGenre().getCode(), s.getScore());
        }
        List<UserBook> read = userBookRepository.findAllByUserIdAndStatusOrderByCreatedAtDesc(userId, UserBookStatus.READ);
        Set<String> liked = new HashSet<>(), disliked = new HashSet<>();
        for (UserBook ub : read) {
            String a = RecommendationRanker.authorKey(ub.getBook().getAuthor());
            if (a == null || ub.getRating() == null) continue;
            if (ub.getRating() >= 4) liked.add(a);
            else if (ub.getRating() <= 2) disliked.add(a);
        }
        disliked.removeAll(liked); // 같은 작가에 좋은 평과 나쁜 평이 다 있으면 중립
        liked.removeAll(disliked);
        Map<String, String> unlocked = new HashMap<>();
        for (UserHeroine uh : userHeroineRepository.findAllByUserId(userId)) {
            if (uh.isUnlocked()) unlocked.put(uh.getHeroine().getGenre().getCode(), uh.getHeroine().getCode());
        }
        return new Context(genres, scores, read, userBookRepository.findAllIsbnByUserId(userId),
                new UserTaste(liked, disliked), unlocked);
    }

    record Context(Map<String, Genre> genres, Map<String, Integer> scores, List<UserBook> read, Set<String> shelf,
                   UserTaste taste, Map<String, String> unlockedByGenre) {
    }

    private int year() {
        return LocalDate.now(clock).getYear();
    }

    /** 테스트용 */
    void clearCaches() {
        recentPopularCache.clear();
        genrePoolCache.clear();
        maniaCache.clear();
        keywordCache.clear();
        lookupCache.clear();
    }
}
