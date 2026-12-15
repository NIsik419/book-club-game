package com.bookclub.game.book.card;

import com.bookclub.game.chat.llm.MinIntervalGate;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class WikipediaBookCardSourceTest {

    static final String DEMIAN = """
            《데미안》은 헤르만 헤세가 1919년에 발표한 소설이다. 싱클레어의 성장을 그린다.

            == 줄거리 ==
            싱클레어는 열 살 무렵 두 세계 사이에서 갈등한다. 데미안을 만나 새로운 눈을 뜬다.

            === 1부 ===
            학교에서 크로머에게 괴롭힘을 당한다.

            == 등장인물 ==
            * 에밀 싱클레어: 주인공
            * 막스 데미안: 친구

            == 평가 ==
            많은 독자에게 사랑받았다.
            """;

    HttpServer server;
    final AtomicInteger calls = new AtomicInteger();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/w/api.php", ex -> {
            calls.incrementAndGet();
            String q = URLDecoder.decode(ex.getRequestURI().getRawQuery(), StandardCharsets.UTF_8);
            String json;
            if (q.contains("list=search")) {
                json = "{\"query\":{\"search\":[{\"title\":\"데미안 (영화)\"},{\"title\":\"데미안 (소설)\"},{\"title\":\"데미안\"}]}}";
            } else if (q.contains("titles=데미안 (소설)")) {
                json = page("데미안 (소설)", DEMIAN);
            } else if (q.contains("titles=데미안")) {
                json = page("데미안", "《데미안》은 다른 사람이 쓴 동명 문서다. 줄거리 없음.");
            } else {
                json = "{\"query\":{\"pages\":[{\"missing\":true}]}}";
            }
            byte[] b = json.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    static String page(String title, String extract) {
        try {
            ObjectMapper om = new ObjectMapper();
            return om.writeValueAsString(java.util.Map.of("query", java.util.Map.of("pages", List.of(
                    java.util.Map.of("title", title, "extract", extract, "fullurl", "https://ko.wikipedia.org/wiki/x")))));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    WikipediaBookCardSource source() {
        return new WikipediaBookCardSource("http://127.0.0.1:" + server.getAddress().getPort(), new ObjectMapper(),
                new MinIntervalGate(0));
    }

    @Test
    void 줄거리와_인물_섹션을_카드로_만든다_파생문서와_동명문서는_거른다() {
        BookCard card = source().find("데미안 (개정판)", "헤르만 헤세 (지은이), 전영애 (옮긴이)").orElseThrow();

        assertThat(card.source()).isEqualTo("위키백과");
        assertThat(card.title()).isEqualTo("데미안 (소설)");
        assertThat(card.intro()).contains("싱클레어의 성장");
        assertThat(card.plot()).contains("두 세계 사이").contains("크로머"); // 하위 섹션(=== 1부 ===) 포함
        assertThat(card.characters()).contains("막스 데미안").doesNotContain("사랑받았다");
        assertThat(card.hasDetail()).isTrue();
    }

    @Test
    void 결과는_캐시되어_두번째는_요청이_없다() {
        WikipediaBookCardSource s = source();
        s.find("데미안", "헤르만 헤세");
        int after = calls.get();
        assertThat(s.find("데미안", "헤르만 헤세")).isPresent();
        assertThat(calls.get()).isEqualTo(after);
    }

    @Test
    void 위키가_429를_주면_Retry_After만큼_기다렸다_한번_더() {
        AtomicInteger first = new AtomicInteger();
        server.removeContext("/w/api.php");
        server.createContext("/w/api.php", ex -> {
            boolean limited = first.getAndIncrement() == 0;
            byte[] b = (limited ? "" : "{\"query\":{\"search\":[]}}").getBytes(StandardCharsets.UTF_8);
            if (limited) ex.getResponseHeaders().add("retry-after", "1");
            ex.sendResponseHeaders(limited ? 429 : 200, b.length == 0 ? -1 : b.length);
            if (b.length > 0) ex.getResponseBody().write(b);
            ex.close();
        });
        assertThat(source().find("데미안", "헤르만 헤세")).isEmpty(); // 검색 결과 없음 = 정상 응답
        assertThat(first.get()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void 저자가_안_맞으면_카드가_없다() {
        assertThat(source().find("데미안", "아무개")).isEmpty();
    }

    @Test
    void 서버가_죽어도_예외_없이_empty() {
        WikipediaBookCardSource s = new WikipediaBookCardSource("http://127.0.0.1:1", new ObjectMapper(), new MinIntervalGate(0));
        assertThat(s.find("데미안", "헤르만 헤세")).isEmpty();
    }

    @Test
    void 문자열_정리() {
        assertThat(WikipediaBookCardSource.cleanTitle("어린 왕자 - 특별판")).isEqualTo("어린 왕자");
        assertThat(WikipediaBookCardSource.cleanTitle("사피엔스 (무삭제 완역본)")).isEqualTo("사피엔스");
        assertThat(WikipediaBookCardSource.authorTokens("유발 하라리 (지은이), 조현욱 (옮긴이)")).containsExactly("유발 하라리", "유발", "하라리");
        String longText = "가나다라마바사. ".repeat(100);
        assertThat(WikipediaBookCardSource.shorten(longText, 100).length()).isLessThanOrEqualTo(100);
    }

    @Test
    void 정보나루_이미지_주소는_카드에_필드가_없다() {
        assertThat(BookCard.class.getRecordComponents()).extracting(c -> c.getName().toLowerCase())
                .noneMatch(n -> n.contains("image") || n.contains("cover"));
    }
}
