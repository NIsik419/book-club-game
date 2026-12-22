package com.bookclub.game.book.card;

import com.bookclub.game.chat.llm.MinIntervalGate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 한국어 위키백과(MediaWiki API)에서 책 문서의 줄거리·등장인물 섹션을 잘라 짧은 카드로 만든다.
 * <ul>
 *   <li>문서 제목에 책 제목이 들어 있고, 본문에 저자 이름이 나오는 문서만 쓴다 (동명 문서 거름). 영화·드라마 등 파생 문서는 제외.</li>
 *   <li>요청은 1초 이상 간격으로 직렬 호출, User-Agent 에는 서비스 이름만 (개인정보 없음).</li>
 *   <li>결과(없음 포함)는 메모리에 캐시. 네트워크 오류는 캐시하지 않고 empty.</li>
 * </ul>
 * 위키백과 본문은 CC BY-SA 이고 출처를 프롬프트에 함께 적는다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "book-card.source", havingValue = "wikipedia", matchIfMissing = true)
public class WikipediaBookCardSource implements BookCardSource {

    static final int INTRO_MAX = 250;
    static final int PLOT_MAX = 600;
    static final int CHARACTERS_MAX = 400;
    private static final Limits CARD = new Limits(INTRO_MAX, PLOT_MAX, CHARACTERS_MAX);
    private static final Limits DEBATE = new Limits(800, 5000, 2500);
    private static final int CACHE_SIZE = 300;
    private static final int MAX_PAGES = 3;
    private static final int RETRIES = 1;

    private static final Pattern HEADING = Pattern.compile("(?m)^(={2,6})\\s*(.+?)\\s*\\1\\s*$");
    private static final Pattern PLOT_HEAD = Pattern.compile("줄거리|시놉시스|내용|개요");
    private static final Pattern CHAR_HEAD = Pattern.compile("등장\\s?인물|주요\\s?인물|인물|캐릭터");
    private static final Pattern DERIVED = Pattern.compile("\\((영화|드라마|애니메이션|만화|음반|앨범|게임|연극|뮤지컬|노래|웹툰|배우|가수)");
    private static final Pattern NOISE = Pattern.compile("[\\s·・\\-.:,()'\"“”‘’]");

    private record Limits(int intro, int plot, int characters) {
    }

    private final String baseUrl;
    private final ObjectMapper objectMapper;
    private final MinIntervalGate gate;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Map<String, Optional<BookCard>> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Optional<BookCard>> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    @Autowired
    public WikipediaBookCardSource(@Value("${book-card.wikipedia.base-url:https://ko.wikipedia.org}") String baseUrl,
                                   ObjectMapper objectMapper) {
        this(baseUrl, objectMapper, new MinIntervalGate(1_000));
    }

    WikipediaBookCardSource(String baseUrl, ObjectMapper objectMapper, MinIntervalGate gate) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.objectMapper = objectMapper;
        this.gate = gate;
    }

    @Override
    public Optional<BookCard> find(String title, String author) {
        String cleanTitle = cleanTitle(title);
        if (cleanTitle.isEmpty()) return Optional.empty();
        List<String> authorTokens = authorTokens(author);
        String key = norm(cleanTitle) + "|" + String.join(",", authorTokens);
        synchronized (cache) {
            Optional<BookCard> hit = cache.get(key);
            if (hit != null) return hit;
        }
        try {
            Optional<BookCard> card = lookup(cleanTitle, authorTokens, CARD);
            synchronized (cache) {
                cache.put(key, card);
            }
            return card;
        } catch (IOException | RuntimeException e) {
            log.warn("위키백과 조회 실패 ({}{}): 카드 없이 진행", e.getClass().getSimpleName(),
                    e instanceof IOException && e.getMessage() != null && e.getMessage().startsWith("위키백과 HTTP") ? " " + e.getMessage() : "");
            return Optional.empty();
        }
    }

    /**
     * 토론거리는 ISBN 당 한 번만 만들어서 여기서는 캐시하지 않는다. 조회 실패는 "없음"과 달리 예외로 알린다 —
     * 빠진 자료로 만든 토론거리가 영구 저장되면 안 된다.
     */
    @Override
    public Optional<BookCard> findForDebate(String title, String author) {
        String cleanTitle = cleanTitle(title);
        if (cleanTitle.isEmpty()) return Optional.empty();
        try {
            return lookup(cleanTitle, authorTokens(author), DEBATE);
        } catch (IOException e) {
            throw new UncheckedIOException("위키백과 조회 실패", e);
        }
    }

    private Optional<BookCard> lookup(String title, List<String> authorTokens, Limits limits) throws IOException {
        Set<String> candidates = new LinkedHashSet<>();
        String first = authorTokens.isEmpty() ? "" : " " + authorTokens.get(0);
        for (String query : List.of(title + first, title)) {
            for (JsonNode hit : api("action", "query", "list", "search", "srsearch", query, "srlimit", "5")
                    .path("query").path("search")) {
                String t = hit.path("title").asText();
                if (norm(t).contains(norm(title)) && !DERIVED.matcher(t).find()) candidates.add(t);
            }
            if (candidates.size() >= MAX_PAGES) break;
        }
        // 제목이 정확히 책 제목(또는 "제목 (소설)")인 문서를 먼저
        List<String> ordered = new ArrayList<>(candidates);
        ordered.sort((a, b) -> Boolean.compare(!mainTitle(a).equals(norm(title)), !mainTitle(b).equals(norm(title))));
        int fetched = 0;
        for (String candidate : ordered) {
            if (fetched++ >= MAX_PAGES) break;
            JsonNode page = api("action", "query", "prop", "extracts|info", "explaintext", "1", "exsectionformat", "wiki",
                    "redirects", "1", "inprop", "url", "titles", candidate).path("query").path("pages").path(0);
            String text = page.path("extract").asText("");
            if (page.path("missing").asBoolean(false) || text.isBlank()) continue;
            if (!authorTokens.isEmpty() && authorTokens.stream().noneMatch(t -> norm(text).contains(norm(t)))) continue;
            BookCard card = toCard(page.path("title").asText(candidate), page.path("fullurl").asText(""), text, limits);
            if (!card.hasDetail() && (card.intro() == null || card.intro().isBlank())) continue;
            return Optional.of(card);
        }
        return Optional.empty();
    }

    /** 본문을 == 제목 == 단위로 나눠 줄거리·인물 섹션(하위 섹션 포함)만 골라 길이를 줄인다 */
    static BookCard toCard(String title, String url, String text) {
        return toCard(title, url, text, CARD);
    }

    private static BookCard toCard(String title, String url, String text, Limits limits) {
        Matcher m = HEADING.matcher(text);
        List<int[]> spans = new ArrayList<>(); // [level, headStart, bodyStart]
        List<String> heads = new ArrayList<>();
        while (m.find()) {
            spans.add(new int[]{m.group(1).length(), m.start(), m.end()});
            heads.add(m.group(2));
        }
        String intro = spans.isEmpty() ? text : text.substring(0, spans.get(0)[1]);
        String plot = "";
        String characters = "";
        for (int i = 0; i < spans.size(); i++) {
            boolean isPlot = plot.isEmpty() && PLOT_HEAD.matcher(heads.get(i)).find();
            boolean isChar = characters.isEmpty() && !isPlot && CHAR_HEAD.matcher(heads.get(i)).find();
            if (!isPlot && !isChar) continue;
            StringBuilder body = new StringBuilder();
            for (int j = i; j < spans.size(); j++) {
                if (j > i && spans.get(j)[0] <= spans.get(i)[0]) break; // 같은 단계 이상의 제목에서 끝
                int end = j + 1 < spans.size() ? spans.get(j + 1)[1] : text.length();
                body.append(' ').append(text, spans.get(j)[2], end);
            }
            if (isPlot) plot = squash(body.toString());
            else characters = squash(body.toString());
        }
        return new BookCard("위키백과", title, url, shorten(intro, limits.intro()), shorten(plot, limits.plot()),
                shorten(characters, limits.characters()));
    }

    private JsonNode api(String... kv) throws IOException {
        StringBuilder q = new StringBuilder(baseUrl).append("/w/api.php?format=json&formatversion=2");
        for (int i = 0; i < kv.length; i += 2) {
            q.append('&').append(kv[i]).append('=').append(URLEncoder.encode(kv[i + 1], StandardCharsets.UTF_8));
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(q.toString())).timeout(Duration.ofSeconds(10))
                .header("user-agent", "BookClubGame/0.1 (university book club game; reading-reply feature)")
                .GET().build();
        try {
            for (int attempt = 0; ; attempt++) {
                gate.await();
                HttpResponse<byte[]> res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
                int status = res.statusCode();
                if (status == 200) return objectMapper.readTree(res.body());
                // 위키백과는 공용 IP 에서 429 를 줄 수 있음: Retry-After(최대 10초)만큼 한 번 더
                if ((status == 429 || status == 503) && attempt < RETRIES) {
                    long wait = res.headers().firstValue("retry-after").map(s -> s.matches("\\d+") ? Long.parseLong(s) : 3L).orElse(3L);
                    Thread.sleep(Math.min(10, Math.max(1, wait)) * 1000);
                    continue;
                }
                throw new IOException("위키백과 HTTP " + status);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("위키백과 호출 중 인터럽트", e);
        }
    }

    // ---------- 문자열 정리 ----------

    /** "데미안 (개정판)", "어린 왕자 - 특별판", "제목: 부제" → 앞쪽 제목만 */
    static String cleanTitle(String title) {
        if (title == null) return "";
        String t = title.replaceAll("\\s*[(\\[].*?[)\\]]", " ").split("\\s+-\\s+|\\s*:\\s*", 2)[0];
        return t.replaceAll("\\s+", " ").strip();
    }

    /** "한강 (지은이), 홍길동 (옮긴이)" / "헤르만 헤세 지음" → 첫 저자 이름 토큰들 (2자 이상) */
    static List<String> authorTokens(String author) {
        if (author == null) return List.of();
        String first = author.split("[,;/]", 2)[0].replaceAll("\\(.*?\\)", " ").replaceAll("(지은이|지음|저|글|그림|옮김)\\s*$", " ").strip();
        if (first.isEmpty()) return List.of();
        List<String> tokens = new ArrayList<>();
        tokens.add(first);
        for (String t : first.split("\\s+")) if (t.length() >= 2 && !tokens.contains(t)) tokens.add(t);
        return tokens;
    }

    private static String mainTitle(String pageTitle) {
        return norm(pageTitle.replaceAll("\\s*\\(.*?\\)\\s*$", ""));
    }

    private static String norm(String s) {
        return NOISE.matcher(s == null ? "" : s).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private static String squash(String s) {
        return s.replaceAll("\\s*\\n\\s*", " ").replaceAll("\\s{2,}", " ").strip();
    }

    /** max 자 안으로 자르되 문장 끝에서 끊는다 */
    static String shorten(String raw, int max) {
        String s = squash(raw == null ? "" : raw);
        if (s.length() <= max) return s;
        String cut = s.substring(0, max);
        int end = Math.max(cut.lastIndexOf("다. "), Math.max(cut.lastIndexOf(". "), cut.lastIndexOf("다.")));
        if (end > max / 2) return cut.substring(0, cut.indexOf('.', end) + 1);
        return cut.strip() + "…";
    }
}
