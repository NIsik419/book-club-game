package com.bookclub.game.book.library;

import com.bookclub.game.book.client.BookApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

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
 */
@Component
@ConditionalOnProperty(name = "library.provider", havingValue = "data4library")
public class HttpLibraryClient implements LibraryClient {

    private final RestClient restClient;
    private final String authKey;

    public HttpLibraryClient(@Value("${library.base-url:http://data4library.kr/api}") String baseUrl,
                             @Value("${library.api-key:}") String authKey) {
        if (authKey == null || authKey.isBlank()) {
            throw new IllegalStateException("library.provider=data4library 인데 LIBRARY_API_KEY 가 비어 있어요. backend/.env 를 확인하세요.");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.authKey = authKey;
    }

    @Override
    public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageSize) {
        JsonNode body = get("/loanItemSrch", q -> {
            q.put("startDt", from.toString());
            q.put("endDt", to.toString());
            if (kdc != null && !kdc.isBlank()) q.put("kdc", kdc);
            q.put("pageSize", String.valueOf(pageSize));
        });
        return books(body, "doc");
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
        java.util.Map<String, String> q = new java.util.LinkedHashMap<>();
        params.accept(q);
        try {
            return restClient.get()
                    .uri(b -> {
                        b.path(path).queryParam("authKey", authKey).queryParam("format", "json");
                        q.forEach(b::queryParam);
                        return b.build();
                    })
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw new BookApiException("정보나루 호출 실패(" + path + "): HTTP " + e.getStatusCode().value());
        } catch (RuntimeException e) {
            // 원인 예외를 붙이지 않는다: 메시지에 URL(authKey 포함)이 들어 있을 수 있음
            throw new BookApiException("정보나루 호출 실패(" + path + "): " + e.getClass().getSimpleName());
        }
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
