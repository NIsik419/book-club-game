package com.bookclub.game.recommend;

import com.bookclub.game.book.UserBook;
import com.bookclub.game.book.UserBookRepository;
import com.bookclub.game.book.UserBookStatus;
import com.bookclub.game.book.client.BookInfo;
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
import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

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
 * 바깥 호출은 {@link RecommendationSources} 가 동시에 부르고 캐시한다. 정보나루가 늦거나 전부 실패해도
 * 마감 시간(recommend.total-timeout) 안에 온 결과와 카카오 검색으로 채운다.
 */
@Slf4j
@Service
public class RecommendationService {

    static final int TOTAL = 10;
    static final String HEAD_HEROINE = "seoha";
    private static final Duration RESULT_TTL = Duration.ofMinutes(10);
    private static final Duration PARTIAL_RESULT_TTL = Duration.ofSeconds(30);
    static final int NO_REPEAT_DAYS = 30;
    /** 표지 조회 뒤 성인 도서로 걸러질 때를 대비해 더 뽑아 두는 수 */
    private static final int SPARES = 3;

    /** 장르 → 장르 풀을 가져올 KDC 대분류. 받은 책은 class_no 로 다시 장르를 가른다 */
    public static final Map<String, List<String>> POOL_KDCS = Map.of(
            "LITERATURE", List.of("8"),
            "MYSTERY", List.of("8"),
            "SF_FANTASY", List.of("8"),
            "ESSAY_POETRY", List.of("8"),
            "SUBCULTURE", List.of("6", "8"),
            "HUMANITIES_SCIENCE", List.of("4", "1"),
            "HISTORY_ART", List.of("9", "6"),
            "BUSINESS_SELFHELP", List.of("3"));

    private final RecommendationSources sources;
    private final GenreRepository genreRepository;
    private final GenreMapper genreMapper;
    private final UserGenreScoreRepository scoreRepository;
    private final UserBookRepository userBookRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final PopularRecommendPolicy popularPolicy;
    private final UserRecommendationLogRepository logRepository;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;
    private final int popularMin;
    private final int popularMax;
    private final Duration sourceTimeout;
    private final Duration totalTimeout;
    private final Clock clock;
    /** 10분. 덜 채워진(partial) 결과는 30초만 둬서 곧 다시 시도한다 */
    private final AsyncCache<ResultKey, RecommendationResponse> results = Caffeine.newBuilder()
            .maximumSize(2000)
            .expireAfter(Expiry.creating((ResultKey k, RecommendationResponse r) ->
                    r.partial() ? PARTIAL_RESULT_TTL : RESULT_TTL))
            .buildAsync();

    public RecommendationService(RecommendationSources sources,
                                 GenreRepository genreRepository, GenreMapper genreMapper,
                                 UserGenreScoreRepository scoreRepository, UserBookRepository userBookRepository,
                                 UserHeroineRepository userHeroineRepository, PopularRecommendPolicy popularPolicy,
                                 UserRecommendationLogRepository logRepository,
                                 PlatformTransactionManager transactionManager,
                                 @Value("${recommend.popular-slots-min:2}") int popularMin,
                                 @Value("${recommend.popular-slots-max:3}") int popularMax,
                                 @Value("${recommend.source-timeout:3500ms}") Duration sourceTimeout,
                                 @Value("${recommend.total-timeout:5s}") Duration totalTimeout) {
        this.sources = sources;
        this.genreRepository = genreRepository;
        this.genreMapper = genreMapper;
        this.scoreRepository = scoreRepository;
        this.userBookRepository = userBookRepository;
        this.userHeroineRepository = userHeroineRepository;
        this.popularPolicy = popularPolicy;
        // 바깥 호출을 기다리는 동안 DB 커넥션을 잡지 않도록, DB 읽기만 짧은 트랜잭션으로 감싼다
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
        this.logRepository = logRepository;
        this.popularMin = Math.max(0, Math.min(popularMin, TOTAL));
        this.popularMax = Math.max(this.popularMin, Math.min(popularMax, TOTAL));
        this.totalTimeout = totalTimeout;
        this.sourceTimeout = sourceTimeout.compareTo(totalTimeout) < 0 ? sourceTimeout : totalTimeout;
        this.clock = Clock.systemDefaultZone();
    }

    // ---- 10권 ----

    public RecommendationResponse recommend(Long userId) {
        return recommend(userId, ThreadLocalRandom.current());
    }

    public RecommendationResponse recommend(Long userId, Random random) {
        Budget budget = new Budget(sourceTimeout, totalTimeout);
        Context ctx = readTx.execute(tx -> context(userId));
        return cached(ResultKey.of(userId, ctx), () -> {
            RecommendationResponse response = compute(ctx, random, budget);
            record(userId, response.books().stream().map(RecommendedBook::isbn13).toList());
            return response;
        });
    }

    /**
     * 유저별 결과 캐시. 같은 유저의 동시 요청은 한 번만 계산한다 (개발 모드의 이중 호출 포함).
     */
    private RecommendationResponse cached(ResultKey key, Supplier<RecommendationResponse> compute) {
        CompletableFuture<RecommendationResponse> mine = new CompletableFuture<>();
        CompletableFuture<RecommendationResponse> running = results.asMap().putIfAbsent(key, mine);
        if (running != null) return running.join();
        try {
            RecommendationResponse response = compute.get();
            mine.complete(response);
            return response;
        } catch (RuntimeException e) {
            results.asMap().remove(key, mine);
            mine.completeExceptionally(e);
            throw e;
        }
    }

    private RecommendationResponse compute(Context ctx, Random random, Budget budget) {
        int popularSlots = popularMin + (popularMax > popularMin ? random.nextInt(popularMax - popularMin + 1) : 0);

        // 1) 요즘 인기 후보 (상위 장르 KDC 의 최근 30일 인기대출). 이 책들은 취향 후보에서 뺀다
        List<String> topGenres = ctx.scores.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(Map.Entry::getKey).limit(3).toList();
        List<CompletableFuture<List<LibraryBook>>> recentCalls = topGenres.stream()
                .map(KdcGenreMapper::popularKdcFor).filter(Objects::nonNull).distinct()
                .map(sources::recentPopular)
                .toList();
        // 2) 취향 칸에 필요한 것도 한꺼번에 부르고, 마감 시간 안에 온 것만 쓴다
        int tasteSlots = TOTAL - popularSlots;
        Map<String, Integer> slots = SlotAllocator.allocate(ctx.scores, tasteSlots);
        Map<String, GenreCalls> calls = new LinkedHashMap<>();
        slots.keySet().forEach(g -> calls.put(g, request(g, ctx)));

        List<LibraryBook> recentPopular = new ArrayList<>();
        recentCalls.forEach(f -> recentPopular.addAll(budget.source(f, List.of(), "최근 인기대출")));
        recentPopular.removeIf(b -> AdultBookFilter.isAdult(b.title(), null));
        Set<String> megaBest = new HashSet<>();
        recentPopular.forEach(b -> megaBest.add(b.isbn13()));
        Set<String> exclude = new HashSet<>(ctx.shelf);
        exclude.addAll(megaBest);
        exclude.addAll(ctx.recent); // 30일 안에 추천한 책. 그러다 10권이 안 되면 아래에서 다시 허용
        Set<String> usedAuthors = new HashSet<>();
        List<Scored> taste = new ArrayList<>();
        Map<String, List<Scored>> leftovers = new LinkedHashMap<>();
        Map<String, List<Candidate>> gathered = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : slots.entrySet()) {
            String genre = e.getKey();
            List<Candidate> candidates = candidates(genre, ctx, calls.get(genre), budget);
            gathered.put(genre, candidates);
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
        popularPool.sort(Comparator.comparing(b -> ctx.recent.contains(b.isbn13()))); // 최근에 안 낸 책 먼저
        List<RecommendedBook> popular = new ArrayList<>();
        Set<String> popularAuthors = new HashSet<>(usedAuthors);
        for (LibraryBook b : popularPool) {
            if (popular.size() >= popularSlots) break;
            String a = RecommendationRanker.authorKey(b.author());
            if (a != null && !popularAuthors.add(a)) continue;
            popular.add(toPopular(b, ctx));
        }

        // 인기 칸이 비면 그 자리는 취향 쪽 남은 후보로 채운다 (정보나루가 꺼져 있을 때 등). 예비분까지 뽑아 둠
        List<RecommendedBook> tasteBooks = new ArrayList<>(taste.stream().map(s -> toTaste(s, ctx)).toList());
        int wanted = TOTAL + SPARES - tasteBooks.size() - popular.size();
        leftovers.values().stream().flatMap(List::stream)
                .filter(s -> exclude.add(s.candidate().isbn13()))
                .sorted(Comparator.comparingDouble(Scored::score).reversed())
                .limit(wanted)
                .forEach(s -> tasteBooks.add(toTaste(s, ctx)));
        // 그래도 모자라면 최근에 추천했던 책을 다시 허용
        wanted = TOTAL + SPARES - tasteBooks.size() - popular.size();
        if (wanted > 0) {
            Set<String> taken = new HashSet<>(ctx.shelf);
            taken.addAll(megaBest);
            tasteBooks.forEach(t -> taken.add(t.isbn13()));
            popular.forEach(t -> taken.add(t.isbn13()));
            gathered.entrySet().stream()
                    .flatMap(e -> RecommendationRanker.rank(e.getValue(), e.getKey(), year(), ctx.taste, taken).stream())
                    .filter(s -> taken.add(s.candidate().isbn13()))
                    .sorted(Comparator.comparingDouble(Scored::score).reversed())
                    .limit(wanted)
                    .forEach(s -> tasteBooks.add(toTaste(s, ctx)));
        }
        List<RecommendedBook> ordered = interleave(
                tasteBooks.subList(0, Math.min(tasteBooks.size(), TOTAL - popular.size())), popular);
        if (tasteBooks.size() > TOTAL - popular.size()) {
            ordered.addAll(tasteBooks.subList(TOTAL - popular.size(), tasteBooks.size()));
        }
        List<RecommendedBook> books = enrich(ordered, budget);
        return new RecommendationResponse(books,
                (int) books.stream().filter(b -> "POPULAR".equals(b.slot())).count(), budget.partial);
    }

    private void record(Long userId, List<String> isbns) {
        LocalDateTime now = LocalDateTime.now(clock);
        writeTx.executeWithoutResult(tx -> {
            logRepository.deleteOlderThan(userId, now.minusDays(NO_REPEAT_DAYS));
            logRepository.saveAll(isbns.stream().map(i -> new UserRecommendationLog(userId, i, now)).toList());
        });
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
    public Optional<RecommendationCard> cardForHeroine(Long userId, Heroine heroine) {
        Optional<RecommendationCard> card = pickCard(userId, heroine);
        card.ifPresent(c -> record(userId, List.of(c.isbn13())));
        return card;
    }

    private Optional<RecommendationCard> pickCard(Long userId, Heroine heroine) {
        Random random = ThreadLocalRandom.current();
        Budget budget = new Budget(sourceTimeout, totalTimeout);
        Genre genre = heroine.getGenre();
        Context ctx = readTx.execute(tx -> context(userId));
        if (popularPolicy.usePopular(random)) {
            String kdc = KdcGenreMapper.popularKdcFor(genre.getCode());
            if (kdc != null) {
                List<LibraryBook> pop = new ArrayList<>(
                        budget.source(sources.recentPopular(kdc), List.<LibraryBook>of(), "최근 인기대출").stream()
                                .filter(b -> !ctx.shelf.contains(b.isbn13()) && !ctx.recent.contains(b.isbn13()))
                                .filter(b -> !AdultBookFilter.isAdult(b.title(), null))
                                .toList());
                Collections.shuffle(pop, random);
                for (LibraryBook b : pop.subList(0, Math.min(3, pop.size()))) {
                    Optional<BookInfo> info = lookup(b.isbn13(), budget).filter(RecommendationService::allowed);
                    if (info.isPresent()) return Optional.of(card(info.get(), genre, heroine.getCode()));
                }
            }
        }
        GenreCalls calls = request(genre.getCode(), ctx);
        List<Candidate> candidates = candidates(genre.getCode(), ctx, calls, budget);
        Set<String> exclude = new HashSet<>(ctx.shelf);
        exclude.addAll(ctx.recent);
        List<Scored> picked = RecommendationRanker.pick(candidates, genre.getCode(), 1, year(), ctx.taste,
                exclude, new HashSet<>(), random);
        if (picked.isEmpty()) { // 다 최근에 추천한 책이면 다시 허용
            picked = RecommendationRanker.pick(candidates, genre.getCode(), 1, year(), ctx.taste,
                    ctx.shelf, new HashSet<>(), random);
        }
        if (!picked.isEmpty()) {
            Candidate c = picked.get(0).candidate();
            Optional<BookInfo> info = lookup(c.isbn13(), budget);
            if (info.isEmpty() || allowed(info.get())) {
                return Optional.of(new RecommendationCard(c.isbn13(), c.title(), c.author(),
                        info.map(BookInfo::cover).orElse(null), genre.getName(), heroine.getCode(),
                        info.map(BookInfo::description).orElse(null)));
            }
        }
        return budget.source(calls.keyword(), List.<BookInfo>of(), "카카오 검색").stream()
                .filter(x -> !ctx.shelf.contains(x.isbn13()) && allowed(x))
                .sorted(Comparator.comparing(x -> ctx.recent.contains(x.isbn13())))
                .findFirst()
                .map(x -> card(x, genre, heroine.getCode()));
    }

    private static boolean allowed(BookInfo b) {
        return !AdultBookFilter.isAdult(b.title(), b.description());
    }

    private static RecommendationCard card(BookInfo b, Genre genre, String heroineCode) {
        return new RecommendationCard(b.isbn13(), b.title(), b.author(), b.cover(), genre.getName(), heroineCode,
                b.description());
    }

    // ---- 후보 모으기 ----

    /** 장르 하나에 필요한 바깥 호출을 전부 띄워 둠 (기다리지 않음) */
    private GenreCalls request(String genreCode, Context ctx) {
        List<UserBook> liked = ctx.read.stream()
                .filter(ub -> ub.getBook().getGenre() != null && genreCode.equals(ub.getBook().getGenre().getCode()))
                .filter(ub -> ub.getRating() != null && ub.getRating() >= 4)
                .limit(5)
                .toList();
        CompletableFuture<List<LibraryBook>> mania = liked.isEmpty()
                ? CompletableFuture.completedFuture(List.of())
                : sources.mania(liked.stream().map(ub -> ub.getBook().getIsbn13()).sorted().toList());
        Genre genre = ctx.genres.get(genreCode);
        return new GenreCalls(liked.isEmpty() ? null : liked.get(0).getBook().getTitle(), mania,
                POOL_KDCS.getOrDefault(genreCode, List.of()).stream().map(sources::genrePool).toList(),
                genre == null ? CompletableFuture.completedFuture(List.of()) : sources.keyword(genre.getSearchKeyword()));
    }

    private List<Candidate> candidates(String genreCode, Context ctx, GenreCalls calls, Budget budget) {
        List<Candidate> out = new ArrayList<>();
        Genre genre = ctx.genres.get(genreCode);

        // 1) 마니아 추천: 이 장르에서 좋게 본 책 기준
        int m = 0;
        for (LibraryBook b : budget.source(calls.mania(), List.<LibraryBook>of(), "마니아 추천")) {
            // 마니아 추천은 같은 장르라는 보장이 없어서 분류가 확실히 다른 장르면 뺀다
            String g = classify(b);
            if (g != null && !g.equals(genreCode) && !sameLiteratureFamily(g, genreCode)) continue;
            out.add(new Candidate(b.isbn13(), b.title(), b.author(), b.publisher(), b.publicationYear(),
                    genreCode, CandidateSource.MANIA, null, m++, calls.seedTitle()));
        }

        // 2) 장르 풀: 1년 인기대출 1~300위 중 이 장르로 분류되는 책
        for (CompletableFuture<List<LibraryBook>> call : calls.pools()) {
            for (LibraryBook b : budget.source(call, List.<LibraryBook>of(), "장르 인기대출")) {
                if (!genreCode.equals(classify(b))) continue;
                out.add(new Candidate(b.isbn13(), b.title(), b.author(), b.publisher(), b.publicationYear(),
                        genreCode, CandidateSource.GENRE_POOL, b.ranking(), 0, null));
            }
        }

        // 3) 카카오 장르 검색어
        if (genre != null) {
            int i = 0;
            for (BookInfo b : budget.source(calls.keyword(), List.<BookInfo>of(), "카카오 검색")) {
                sources.remember(b);
                if (AdultBookFilter.isAdult(b.title(), b.description())) continue;
                // 스텁처럼 카테고리를 주는 경우엔 장르가 다른 책을 거름. 카카오는 카테고리가 없어서 검색어를 믿음
                Optional<Genre> g = genreMapper.map(b.categoryName());
                if (g.isPresent() && !g.get().getCode().equals(genreCode)) continue;
                out.add(new Candidate(b.isbn13(), b.title(), b.author(), b.publisher(), b.pubDate(),
                        genreCode, CandidateSource.KEYWORD, null, i++, null));
            }
        }
        out.removeIf(c -> AdultBookFilter.isAdult(c.title(), null));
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

    private Optional<BookInfo> lookup(String isbn13, Budget budget) {
        return budget.total(sources.lookup(isbn13), Optional.empty(), "ISBN 조회");
    }

    /** 표지는 카카오에서 (정보나루 이미지는 저장·재배포 금지). 동시에 조회하고, 못 받은 책은 표지 없이 */
    private List<RecommendedBook> enrich(List<RecommendedBook> books, Budget budget) {
        List<CompletableFuture<Optional<BookInfo>>> calls = books.stream().map(b -> sources.lookup(b.isbn13())).toList();
        List<RecommendedBook> out = new ArrayList<>();
        for (int i = 0; i < books.size() && out.size() < TOTAL; i++) {
            RecommendedBook b = books.get(i);
            Optional<BookInfo> info = budget.total(calls.get(i), Optional.empty(), "ISBN 조회");
            if (info.isPresent() && AdultBookFilter.isAdult(info.get().title(), info.get().description())) continue;
            out.add(new RecommendedBook(b.isbn13(),
                    info.map(BookInfo::title).filter(t -> !t.isBlank()).orElse(b.title()),
                    info.map(BookInfo::author).filter(t -> !t.isBlank()).orElse(b.author()),
                    info.map(BookInfo::publisher).orElse(b.publisher()),
                    info.map(BookInfo::cover).orElse(null),
                    b.genreCode(), b.genreName(), b.recommendedBy(), b.slot(), b.reason()));
        }
        return out;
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

    private static RecommendedBook display(String isbn, String title, String author, String publisher, String genreCode,
                                           String genreName, String by, String slot, String reason) {
        return new RecommendedBook(isbn, title, author, publisher, null, genreCode, genreName, by, slot, reason);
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
                new UserTaste(liked, disliked), unlocked,
                logRepository.findIsbnsSince(userId, LocalDateTime.now(clock).minusDays(NO_REPEAT_DAYS)));
    }

    record Context(Map<String, Genre> genres, Map<String, Integer> scores, List<UserBook> read, Set<String> shelf,
                   UserTaste taste, Map<String, String> unlockedByGenre, Set<String> recent) {
    }

    private int year() {
        return LocalDate.now(clock).getYear();
    }

    /**
     * 유저 id 와 추천에 영향을 주는 상태 전부. id 가 있어서 남의 결과가 섞이지 않고,
     * 책을 등록하는 등 상태가 바뀌면 10분을 안 기다리고 새로 계산한다.
     */
    private record ResultKey(Long userId, Set<String> shelf, Map<String, Integer> scores,
                             Map<String, String> unlocked, UserTaste taste, List<String> ratings) {
        static ResultKey of(Long userId, Context ctx) {
            return new ResultKey(userId, ctx.shelf, ctx.scores, ctx.unlockedByGenre, ctx.taste,
                    ctx.read.stream().map(ub -> ub.getBook().getIsbn13() + ":" + ub.getRating()).toList());
        }
    }

    private record GenreCalls(String seedTitle, CompletableFuture<List<LibraryBook>> mania,
                              List<CompletableFuture<List<LibraryBook>>> pools,
                              CompletableFuture<List<BookInfo>> keyword) {
    }

    /**
     * 요청 하나의 시간 예산. 정보나루·검색은 source 마감까지, 표지 조회는 total 마감까지만 기다린다.
     * 늦거나 실패한 것은 버리고 partial 로 표시 (호출 자체는 취소하지 않아서 결과는 캐시에 남는다).
     */
    private static final class Budget {
        private final long sourceDeadline;
        private final long totalDeadline;
        boolean partial;

        Budget(Duration source, Duration total) {
            long now = System.nanoTime();
            this.sourceDeadline = now + source.toNanos();
            this.totalDeadline = now + total.toNanos();
        }

        <T> T source(CompletableFuture<T> call, T fallback, String what) {
            return await(call, sourceDeadline, fallback, what);
        }

        <T> T total(CompletableFuture<T> call, T fallback, String what) {
            return await(call, totalDeadline, fallback, what);
        }

        private <T> T await(CompletableFuture<T> call, long deadline, T fallback, String what) {
            try {
                return call.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                log.warn("추천: {} 시간 초과, 빼고 진행", what);
            } catch (ExecutionException e) {
                // 외부 클라이언트의 BookApiException 메시지에는 키·URL 이 없다
                log.debug("추천: {} 실패({}), 빼고 진행", what, e.getCause().getClass().getSimpleName());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            partial = true;
            return fallback;
        }
    }

    /** 테스트용 */
    void clearCaches() {
        results.synchronous().invalidateAll();
        sources.clear();
    }
}
