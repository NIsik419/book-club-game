package com.bookclub.game.book.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KakaoBookClientTest {

    private static final String SAMPLE = """
            {"meta":{"total_count":3},
             "documents":[
              {"title":"용의자 X의 헌신","contents":"천재 수학자와 형사의 대결","url":"x","isbn":"8984370584 9788984370586",
               "datetime":"2012-05-01T00:00:00.000+09:00","authors":["히가시노 게이고","양윤옥"],"publisher":"현대문학",
               "translators":["양윤옥"],"price":13000,"sale_price":11700,"thumbnail":"https://t1.kakaocdn.net/a.jpg","status":"정상판매"},
              {"title":"ISBN10만 있는 책","contents":"","isbn":"8984370584","datetime":"","authors":[],"publisher":"p","thumbnail":""},
              {"title":"ISBN13만 있는 책","contents":"소개","isbn":" 9788984370999","datetime":"2020-01-02T00:00:00.000+09:00","authors":["a"],"publisher":"p","thumbnail":""}
             ]}
            """;

    @Test
    void 카카오_응답을_BookInfo로_바꾼다() throws Exception {
        List<BookInfo> books = KakaoBookClient.parse(new ObjectMapper().readTree(SAMPLE));

        assertThat(books).hasSize(2); // ISBN13 없는 책은 스킵
        BookInfo first = books.get(0);
        assertThat(first.isbn13()).isEqualTo("9788984370586");
        assertThat(first.author()).isEqualTo("히가시노 게이고, 양윤옥");
        assertThat(first.pubDate()).isEqualTo("2012-05-01");
        assertThat(first.cover()).isEqualTo("https://t1.kakaocdn.net/a.jpg");
        assertThat(first.categoryName()).isNull(); // 카카오는 카테고리가 없음
        assertThat(books.get(1).isbn13()).isEqualTo("9788984370999");
        assertThat(books.get(1).cover()).isNull();
    }

    @Test
    void 카카오_meta_is_end와_페이지_상한을_반영한다() throws Exception {
        String moreJson = SAMPLE.replace("\"total_count\":3", "\"total_count\":40,\"is_end\":false");
        BookSearchClient.BookSearchPage p1 = KakaoBookClient.parsePage(new ObjectMapper().readTree(moreJson), 1);
        assertThat(p1.page()).isEqualTo(1);
        assertThat(p1.isEnd()).isFalse();
        assertThat(p1.items()).hasSize(2);

        BookSearchClient.BookSearchPage p50 = KakaoBookClient.parsePage(new ObjectMapper().readTree(moreJson), 99);
        assertThat(p50.page()).isEqualTo(50);
        assertThat(p50.isEnd()).isTrue();
    }

    @Test
    void 키가_없으면_기동을_거부한다() {
        assertThatThrownBy(() -> new KakaoBookClient("http://localhost:1", " "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("KAKAO_REST_KEY");
    }

    @Test
    void 호출이_실패해도_예외_메시지에_키가_없다() {
        KakaoBookClient client = new KakaoBookClient("http://localhost:1", "SECRET-KEY-123");
        assertThatThrownBy(() -> client.search("추리"))
                .isInstanceOf(BookApiException.class)
                .satisfies(e -> {
                    assertThat(e.getMessage()).doesNotContain("SECRET-KEY-123");
                    assertThat(e.getCause()).isNull();
                });
    }
}
