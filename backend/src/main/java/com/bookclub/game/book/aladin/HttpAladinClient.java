package com.bookclub.game.book.aladin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 실제 알라딘 Open API (TTB 키 필요). aladin.mode=http 일 때만 등록.
 * 알라딘은 output=js 응답을 text/javascript 로 주는 경우가 있어 문자열로 받아 직접 파싱함.
 */
@Component
@ConditionalOnProperty(name = "aladin.mode", havingValue = "http")
public class HttpAladinClient implements AladinClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String ttbKey;

    public HttpAladinClient(@Value("${aladin.base-url}") String baseUrl,
                            @Value("${aladin.ttb-key}") String ttbKey,
                            ObjectMapper objectMapper) {
        if (ttbKey == null || ttbKey.isBlank()) {
            throw new IllegalStateException("aladin.mode=http 인데 ALADIN_TTB_KEY 가 비어 있어요.");
        }
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
        this.ttbKey = ttbKey;
    }

    @Override
    public List<AladinBook> search(String query) {
        String body = restClient.get()
                .uri(b -> b.path("/ItemSearch.aspx")
                        .queryParam("ttbkey", ttbKey)
                        .queryParam("Query", query)
                        .queryParam("QueryType", "Keyword")
                        .queryParam("SearchTarget", "Book")
                        .queryParam("MaxResults", 20)
                        .queryParam("start", 1)
                        .queryParam("Cover", "MidBig")
                        .queryParam("output", "js")
                        .queryParam("Version", "20131101")
                        .build())
                .retrieve()
                .body(String.class);
        return parse(body);
    }

    @Override
    public Optional<AladinBook> lookup(String isbn13) {
        String body = restClient.get()
                .uri(b -> b.path("/ItemLookUp.aspx")
                        .queryParam("ttbkey", ttbKey)
                        .queryParam("itemIdType", "ISBN13")
                        .queryParam("ItemId", isbn13)
                        .queryParam("Cover", "MidBig")
                        .queryParam("output", "js")
                        .queryParam("Version", "20131101")
                        .build())
                .retrieve()
                .body(String.class);
        return parse(body).stream().findFirst();
    }

    List<AladinBook> parse(String body) {
        if (body == null || body.isBlank()) return List.of();
        try {
            String json = body.strip();
            if (json.endsWith(";")) json = json.substring(0, json.length() - 1);
            JsonNode items = objectMapper.readTree(json).path("item");
            List<AladinBook> result = new ArrayList<>();
            for (JsonNode item : items) {
                String isbn13 = item.path("isbn13").asText("");
                if (isbn13.isBlank()) continue; // ISBN13 없는 상품은 스킵
                result.add(new AladinBook(
                        isbn13,
                        item.path("title").asText(),
                        item.path("author").asText(),
                        item.path("publisher").asText(),
                        item.path("cover").asText(null),
                        item.path("categoryName").asText(),
                        item.path("pubDate").asText(),
                        item.path("description").asText()));
            }
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("알라딘 응답 파싱 실패", e);
        }
    }
}
