package com.bookclub.game.book.client;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

/**
 * 카카오 책 검색 (GET https://dapi.kakao.com/v3/search/book, 헤더 Authorization: KakaoAK {REST API 키}).
 * book.provider=kakao 일 때만 등록. 키는 KAKAO_REST_KEY 환경변수/.env 에서만 읽는다.
 * <p>
 * 카카오 응답에는 카테고리가 없어서 categoryName 은 null → 장르는 BookGenreResolver 가 보완.
 * 소개글(contents)은 카카오가 앞부분만(약 100자) 잘라서 줌.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "book.provider", havingValue = "kakao")
public class KakaoBookClient implements BookSearchClient {

    private static final int PAGE_SIZE = 20;

    private final RestClient restClient;

    public KakaoBookClient(@Value("${kakao.base-url:https://dapi.kakao.com}") String baseUrl,
                           @Value("${kakao.rest-key:}") String restKey) {
        if (restKey == null || restKey.isBlank()) {
            throw new IllegalStateException("book.provider=kakao 인데 KAKAO_REST_KEY 가 비어 있어요. backend/.env 를 확인하세요.");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader("Authorization", "KakaoAK " + restKey.strip())
                .build();
        log.info("책 검색: 카카오");
    }

    /** 제목 검색: target=title 로 제목에만 맞춰서 관련 없는 책이 섞이는 걸 줄임 */
    @Override
    public BookSearchPage searchPage(String query, int page) {
        int p = BookSearchClient.clampPage(page);
        if (query == null || query.isBlank()) return new BookSearchPage(List.of(), p, true);
        return callPage(query.strip(), "title", p);
    }

    /** 장르 키워드 검색: target 없이 제목·저자·출판사 전체에서 찾음 */
    @Override
    public List<BookInfo> searchByKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) return List.of();
        return callPage(keyword.strip(), null, 1).items();
    }

    /** ISBN 으로 한 권 찾기 (target=isbn) */
    @Override
    public Optional<BookInfo> lookup(String isbn13) {
        if (isbn13 == null || isbn13.isBlank()) return Optional.empty();
        return callPage(isbn13.strip(), "isbn", 1).items().stream()
                .filter(b -> b.isbn13().equals(isbn13.strip()))
                .findFirst();
    }

    private BookSearchPage callPage(String query, String target, int page) {
        try {
            JsonNode body = restClient.get()
                    .uri(b -> {
                        b.path("/v3/search/book")
                                .queryParam("query", query)
                                .queryParam("size", PAGE_SIZE)
                                .queryParam("page", page);
                        if (target != null) b.queryParam("target", target);
                        return b.build();
                    })
                    .retrieve()
                    .body(JsonNode.class);
            return parsePage(body, page);
        } catch (RestClientResponseException e) {
            // 메시지에 요청 정보를 싣지 않는다
            throw new BookApiException("카카오 책 검색 실패: HTTP " + e.getStatusCode().value());
        } catch (RuntimeException e) {
            throw new BookApiException("카카오 책 검색 호출 실패: " + e.getClass().getSimpleName());
        }
    }

    static BookSearchPage parsePage(JsonNode body, int page) {
        int p = BookSearchClient.clampPage(page);
        List<BookInfo> items = parse(body);
        boolean metaEnd = body == null || body.path("meta").path("is_end").asBoolean(true);
        boolean isEnd = metaEnd || p >= MAX_PAGE || items.isEmpty();
        return new BookSearchPage(items, p, isEnd);
    }

    static List<BookInfo> parse(JsonNode body) {
        List<BookInfo> result = new ArrayList<>();
        if (body == null) return result;
        for (JsonNode doc : body.path("documents")) {
            String isbn13 = pickIsbn13(doc.path("isbn").asText(""));
            if (isbn13 == null) continue; // ISBN13 없는 책은 서재에 못 넣으니 스킵
            result.add(new BookInfo(
                    isbn13,
                    doc.path("title").asText(),
                    String.join(", ", StreamSupport.stream(doc.path("authors").spliterator(), false).map(JsonNode::asText).toList()),
                    doc.path("publisher").asText(),
                    blankToNull(doc.path("thumbnail").asText("")),
                    null,
                    datePart(doc.path("datetime").asText("")),
                    doc.path("contents").asText("")));
        }
        return result;
    }

    /** 카카오 isbn 필드는 "ISBN10 ISBN13", "ISBN10", " ISBN13" 처럼 공백으로 이어져 옴 */
    static String pickIsbn13(String raw) {
        for (String token : raw.strip().split("\\s+")) {
            if (token.length() == 13) return token;
        }
        return null;
    }

    private static String datePart(String datetime) {
        return datetime.length() >= 10 ? datetime.substring(0, 10) : datetime;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
