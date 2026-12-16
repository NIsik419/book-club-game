package com.bookclub.game.book.library;

import com.bookclub.game.book.client.BookApiException;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 도서관 정보나루 (매뉴얼 v20260620). library.provider=data4library 일 때만 등록.
 * 인증키 authKey 는 쿼리스트링이라 Spring 기본 예외 메시지(요청 URL 포함)를 그대로 쓰면 로그에 키가 샌다 →
 * 모든 실패를 {@link BookApiException}(URL·키 없음)으로 바꿔서 던진다. 이 클래스에서 URL 을 로그로 남기지 않는다.
 * <p>
 * 응답 필드명은 매뉴얼 요약 기준이고 아직 실제 호출로 확인하지 못했다(README 참고).
 * 그래서 JSON 구조가 조금 달라도 읽히도록 느슨하게 파싱한다.
 * <p>
 * 정보나루는 키 승인 전(vitalizationErr)이나 키가 틀렸을 때도 HTTP 200 에 오류 내용을 담아 줄 수 있다.
 * 그런 응답·HTTP 오류·시간 초과·빈 응답은 전부 경고 로그 한 줄 + {@link BookApiException} 으로 바꾼다.
 * 부르는 쪽(인기 추천 칸, 장르 보완)은 이 예외를 잡고 카카오 검색·키워드 판별로 그대로 이어 간다.
 * 키가 비어 있으면 기동은 하되 호출마다 바로 실패시켜서(네트워크 호출 없음) 같은 경로로 넘어가게 한다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "library.provider", havingValue = "data4library")
public class HttpLibraryClient implements LibraryClient {

    /** 정보나루가 오류를 알릴 때 쓰는 것으로 보이는 필드 이름(소문자 비교). 매뉴얼 확인 전이라 넓게 잡음 */
    private static final java.util.Set<String> ERROR_FIELDS =
            java.util.Set.of("error", "errcode", "errmsg", "errorcode", "errormsg", "errormessage", "vitalizationerr");

    private final RestClient restClient;
    private final String authKey;
    private int maxRetries = 1;
    /** 연속 실패하면 잠깐 아예 안 부름 → 부르는 쪽은 바로 카카오 fallback 으로 */
    private CircuitBreaker breaker = new CircuitBreaker(3, Duration.ofSeconds(90), Clock.systemUTC());

    private static final long RETRY_BACKOFF_MS = 200;

    @Autowired // 생성자가 2개라 Spring 이 쓸 것을 지정해야 함 (아래 것은 테스트용)
    public HttpLibraryClient(@Value("${library.base-url:http://data4library.kr/api}") String baseUrl,
                             @Value("${library.api-key:}") String authKey,
                             @Value("${library.connect-timeout:2s}") Duration connectTimeout,
                             @Value("${library.read-timeout:4s}") Duration readTimeout,
                             @Value("${library.max-retries:1}") int maxRetries,
                             @Value("${library.breaker-failures:3}") int breakerFailures,
                             @Value("${library.breaker-open:90s}") Duration breakerOpen) {
        this(baseUrl, authKey, connectTimeout, readTimeout);
        this.maxRetries = Math.max(0, Math.min(1, maxRetries)); // 설정으로도 1번을 넘기지 않는다
        this.breaker = new CircuitBreaker(breakerFailures, breakerOpen, Clock.systemUTC());
    }

    HttpLibraryClient(String baseUrl, String authKey, Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.authKey = authKey == null ? "" : authKey.strip();
        if (this.authKey.isEmpty()) {
            log.warn("library.provider=data4library 인데 LIBRARY_API_KEY 가 비어 있어요. 정보나루 없이 카카오·키워드로만 돌아요 (backend/.env 확인)");
        }
    }

    @Override
    public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageSize) {
        return popularLoans(from, to, kdc, 1, pageSize);
    }

    @Override
    public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageNo, int pageSize) {
        JsonNode body = get("/loanItemSrch", q -> {
            q.put("startDt", from.toString());
            q.put("endDt", to.toString());
            if (kdc != null && !kdc.isBlank()) q.put("kdc", kdc);
            q.put("pageNo", String.valueOf(Math.max(1, pageNo)));
            q.put("pageSize", String.valueOf(pageSize));
        });
        return books(body, "doc");
    }

    /**
     * 진단용: 응답 JSON 을 그대로 돌려줌(오류 검사 없이). {@link LibraryProbe} 만 씀.
     * 키를 바꿔 부를 수 있게 해서, 틀린 키일 때 정보나루가 어떤 모양으로 오류를 주는지도 본다.
     */
    JsonNode rawForProbe(String path, java.util.Map<String, String> params, String keyOverride) {
        String key = keyOverride != null ? keyOverride : authKey;
        try {
            return restClient.get()
                    .uri(b -> {
                        b.path(path).queryParam("authKey", key).queryParam("format", "json");
                        params.forEach(b::queryParam);
                        return b.build();
                    })
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw new BookApiException("HTTP " + e.getStatusCode().value());
        } catch (RuntimeException e) {
            throw new BookApiException(e.getClass().getSimpleName());
        }
    }

    /** 긴 출력에서 인증키만 가림 (safe() 와 달리 줄바꿈·길이는 그대로) */
    String maskKey(String text) {
        return authKey.isEmpty() ? text : text.replace(authKey, "***");
    }

    @Override
    public List<LibraryBook> recommendations(List<String> isbn13s, RecommendType type) {
        if (isbn13s == null || isbn13s.isEmpty()) return List.of();
        List<String> limited = isbn13s.size() > 5 ? isbn13s.subList(0, 5) : isbn13s; // 한 번에 최대 5개
        JsonNode body = get("/recommandList", q -> {
            q.put("isbn13", String.join(";", limited));
            q.put("type", type.param());
        });
        return books(body, "book");
    }

    @Override
    public Optional<LibraryDetail> detail(String isbn13) {
        JsonNode body = get("/srchDtlList", q -> q.put("isbn13", isbn13));
        JsonNode book = findWithField(body, "class_no");
        if (book == null) return Optional.empty();
        return Optional.of(new LibraryDetail(isbn13, text(book, "class_no"), text(book, "class_nm"), text(book, "description")));
    }

    @Override
    public List<LibraryKeyword> keywords(String isbn13) {
        JsonNode body = get("/keywordList", q -> q.put("isbn13", isbn13));
        List<LibraryKeyword> result = new ArrayList<>();
        collectKeywords(body, result);
        return result;
    }

    // ---- 호출 ----

    private JsonNode get(String path, Consumer<java.util.Map<String, String>> params) {
        if (authKey.isEmpty()) {
            throw new BookApiException("정보나루 호출 안 함(" + path + "): LIBRARY_API_KEY 없음");
        }
        java.util.Map<String, String> q = new java.util.LinkedHashMap<>();
        params.accept(q);
        if (!breaker.tryAcquire()) {
            // 열린 동안에는 호출마다 경고를 남기지 않는다
            throw new BookApiException("정보나루 호출 안 함(" + path + "): 연속 실패로 잠시 중단");
        }
        JsonNode body;
        try {
            body = fetch(path, q);
        } catch (RestClientResponseException e) {
            throw fail("정보나루 호출 실패(" + path + "): HTTP " + e.getStatusCode().value());
        } catch (RuntimeException e) {
            // 원인 예외를 붙이지 않는다: 메시지에 URL(authKey 포함)이 들어 있을 수 있음.
            // 시간 초과는 ResourceAccessException, JSON 이 아닌 응답(XML·HTML)은 변환 예외로 여기 온다
            throw fail("정보나루 호출 실패(" + path + "): " + e.getClass().getSimpleName());
        }
        if (body == null || body.isMissingNode() || body.isNull()) {
            throw fail("정보나루 응답 없음(" + path + ")");
        }
        String error = errorOf(body);
        if (error != null) {
            throw fail("정보나루 오류 응답(" + path + "): " + safe(error));
        }
        breaker.success();
        return body;
    }

    /** 연결 실패·시간 초과·5xx 만 한 번 더 부른다. 4xx·해석 실패는 다시 불러도 같아서 바로 던짐 */
    private JsonNode fetch(String path, java.util.Map<String, String> q) {
        for (int attempt = 0; ; attempt++) {
            try {
                return restClient.get()
                        .uri(b -> {
                            b.path(path).queryParam("authKey", authKey).queryParam("format", "json");
                            q.forEach(b::queryParam);
                            return b.build();
                        })
                        .retrieve()
                        .body(JsonNode.class);
            } catch (RuntimeException e) {
                if (attempt >= maxRetries || !retryable(e)) throw e;
                try {
                    Thread.sleep(RETRY_BACKOFF_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    private static boolean retryable(RuntimeException e) {
        if (e instanceof RestClientResponseException r) return r.getStatusCode().is5xxServerError();
        if (e instanceof ResourceAccessException) return true;
        for (Throwable t = e.getCause(); t != null; t = t.getCause()) {
            if (t instanceof java.net.SocketTimeoutException) return true; // 본문을 읽다가 끊긴 경우
        }
        return false;
    }

    private BookApiException fail(String message) {
        log.warn("{} → 카카오 검색/키워드 판별로 대신함", message); // 메시지에 URL·키 없음
        if (breaker.failure()) log.warn("정보나루가 연속으로 실패해서 잠시 부르지 않음");
        return new BookApiException(message);
    }

    /**
     * 오류 응답이면 그 내용(코드나 메시지), 정상이면 null.
     * 최상위와 response 바로 아래만 본다 — 책 데이터 안의 같은 이름 필드를 오류로 오해하지 않게.
     */
    static String errorOf(JsonNode root) {
        if (!root.isObject()) return "JSON 객체가 아님";
        for (JsonNode level : List.of(root, root.path("response"))) {
            if (!level.isObject()) continue;
            var it = level.fields();
            while (it.hasNext()) {
                var e = it.next();
                if (!ERROR_FIELDS.contains(e.getKey().toLowerCase(java.util.Locale.ROOT))) continue;
                JsonNode v = e.getValue();
                if (v == null || v.isNull() || v.isMissingNode()) continue;
                String text = v.isValueNode() ? v.asText() : v.toString();
                if (text.isBlank() || text.equals("0") || text.equalsIgnoreCase("false")) continue;
                return e.getKey() + "=" + text;
            }
        }
        return null;
    }

    /** 서버가 요청값(authKey)을 되돌려 줄 수도 있으니 지우고, 로그가 길어지지 않게 자른다 */
    private String safe(String text) {
        String s = authKey.isEmpty() ? text : text.replace(authKey, "***");
        s = s.replaceAll("\\s+", " ");
        return s.length() > 120 ? s.substring(0, 120) + "…" : s;
    }

    // ---- 파싱 (느슨하게) ----

    /** docs[] 안의 wrapper 필드(doc 또는 book)에서 책을 꺼냄. wrapper 가 없으면 docs 원소 자체를 책으로 봄 */
    static List<LibraryBook> books(JsonNode root, String wrapper) {
        List<LibraryBook> result = new ArrayList<>();
        if (root == null) return result;
        JsonNode docs = root.path("response").path("docs");
        if (docs.isMissingNode()) docs = root.path("docs");
        for (JsonNode d : docs) {
            JsonNode b = d.has(wrapper) ? d.path(wrapper) : d;
            String isbn = text(b, "isbn13");
            if (isbn == null || isbn.isBlank()) continue;
            result.add(new LibraryBook(isbn, text(b, "bookname"), text(b, "authors"), text(b, "publisher"),
                    text(b, "publication_year"), text(b, "class_no"), text(b, "class_nm"),
                    integer(b, "loan_count"), integer(b, "ranking")));
        }
        return result;
    }

    /** 트리 어딘가에서 field 를 가진 첫 객체 */
    static JsonNode findWithField(JsonNode node, String field) {
        if (node == null) return null;
        if (node.isObject()) {
            if (node.has(field)) return node;
            for (JsonNode child : node) {
                JsonNode found = findWithField(child, field);
                if (found != null) return found;
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                JsonNode found = findWithField(child, field);
                if (found != null) return found;
            }
        }
        return null;
    }

    static void collectKeywords(JsonNode node, List<LibraryKeyword> out) {
        if (node == null) return;
        if (node.isObject() && node.has("word")) {
            String weight = text(node, "weight");
            out.add(new LibraryKeyword(node.path("word").asText(), weight == null ? 0 : parseDouble(weight)));
            return;
        }
        for (JsonNode child : node) collectKeywords(child, out);
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isMissingNode() || v.isNull() ? null : v.asText();
    }

    private static Integer integer(JsonNode n, String field) {
        String v = text(n, field);
        if (v == null) return null;
        try {
            return Integer.valueOf(v.replace(",", "").strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static double parseDouble(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
