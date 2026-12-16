package com.bookclub.game.book.library;

import com.bookclub.game.book.client.BookApiException;
import com.bookclub.game.book.library.LibraryClient.LibraryBook;
import com.bookclub.game.book.library.LibraryClient.LibraryKeyword;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 응답 모양은 매뉴얼 요약 기준(실제 호출 미확인). 구조가 조금 달라도 읽히는지 본다 */
class HttpLibraryClientTest {

    private final ObjectMapper om = new ObjectMapper();

    @Test
    void 인기대출_docs_doc_구조를_읽는다() throws Exception {
        JsonNode body = om.readTree("""
                {"response":{"docs":[
                  {"doc":{"ranking":"1","bookname":"소년이 온다","authors":"한강","publisher":"창비","publication_year":"2014",
                          "isbn13":"9788936434120","class_no":"813.7","class_nm":"문학>한국문학>소설","loan_count":"1,234",
                          "bookImageURL":"http://example/img.jpg"}},
                  {"doc":{"ranking":"2","bookname":"ISBN 없는 책"}}]}}
                """);
        List<LibraryBook> books = HttpLibraryClient.books(body, "doc");

        assertThat(books).hasSize(1);
        assertThat(books.get(0).isbn13()).isEqualTo("9788936434120");
        assertThat(books.get(0).loanCount()).isEqualTo(1234);
        assertThat(books.get(0).ranking()).isEqualTo(1);
        assertThat(books.get(0).kdcNo()).isEqualTo("813.7");
    }

    @Test
    void 추천도서_docs_book_구조를_읽는다() throws Exception {
        JsonNode body = om.readTree("""
                {"response":{"docs":[{"book":{"bookname":"A","authors":"x","isbn13":"9780000000001","class_no":"843.6"}}]}}
                """);
        assertThat(HttpLibraryClient.books(body, "book")).extracting(LibraryBook::title).containsExactly("A");
    }

    @Test
    void 상세는_구조가_달라도_class_no를_찾는다() throws Exception {
        JsonNode body = om.readTree("""
                {"response":{"detail":[{"book":{"bookname":"A","class_no":"325.1","class_nm":"경영","description":"소개"}}]}}
                """);
        JsonNode found = HttpLibraryClient.findWithField(body, "class_no");
        assertThat(found).isNotNull();
        assertThat(found.path("description").asText()).isEqualTo("소개");
        assertThat(HttpLibraryClient.findWithField(om.readTree("{\"response\":{}}"), "class_no")).isNull();
    }

    @Test
    void 키워드와_가중치를_모은다() throws Exception {
        JsonNode body = om.readTree("""
                {"response":{"items":[{"item":{"word":"추리","weight":"2.5"}},{"item":{"word":"탐정","weight":"1"}}]}}
                """);
        List<LibraryKeyword> out = new ArrayList<>();
        HttpLibraryClient.collectKeywords(body, out);
        assertThat(out).extracting(LibraryKeyword::word).containsExactly("추리", "탐정");
        assertThat(out.get(0).weight()).isEqualTo(2.5);
    }

    @Test
    void 호출이_실패해도_예외_메시지와_원인에_키가_없다() {
        HttpLibraryClient client = new HttpLibraryClient("http://localhost:1/api", "SECRET-AUTHKEY-999", java.time.Duration.ofSeconds(2), java.time.Duration.ofSeconds(4));
        assertThatThrownBy(() -> client.detail("9788936434120"))
                .isInstanceOf(BookApiException.class)
                .satisfies(e -> {
                    assertThat(e.getMessage()).doesNotContain("SECRET-AUTHKEY-999");
                    assertThat(e.getCause()).isNull();
                });
    }

    @Test
    void 키가_없어도_기동은_하고_호출만_바로_실패한다() {
        HttpLibraryClient client = new HttpLibraryClient("http://localhost:1/api", "", java.time.Duration.ofSeconds(2), java.time.Duration.ofSeconds(4));
        assertThatThrownBy(() -> client.popularLoans(java.time.LocalDate.now().minusDays(30), java.time.LocalDate.now(), "8", 10))
                .isInstanceOf(BookApiException.class)
                .hasMessageContaining("LIBRARY_API_KEY");
    }
}
