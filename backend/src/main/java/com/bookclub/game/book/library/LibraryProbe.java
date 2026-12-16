package com.bookclub.game.book.library;

import com.bookclub.game.book.client.BookApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 정보나루 실제 응답 모양 확인용. 평소엔 안 돌고, 아래처럼 켜면 엔드포인트마다 한 번씩 불러서
 * JSON 구조(필드 이름·타입·앞쪽 값 조금)와 우리 파서가 몇 권을 읽었는지 찍고 서버를 끈다. 인증키는 *** 로 가린다.
 * <pre>
 * LIBRARY_PROVIDER=data4library  (+ LIBRARY_API_KEY)  ./gradlew bootRun --args="--library.probe=true"
 * </pre>
 * 마지막에 일부러 틀린 키로도 한 번 불러서 오류 응답 모양을 본다.
 */
@Component
@ConditionalOnProperty(name = "library.probe", havingValue = "true")
public class LibraryProbe implements ApplicationRunner {

    private final LibraryClient client;
    private final ConfigurableApplicationContext ctx;
    private final boolean exitAfter;

    public LibraryProbe(LibraryClient client, ConfigurableApplicationContext ctx,
                        @Value("${library.probe-exit:true}") boolean exitAfter) {
        this.client = client;
        this.ctx = ctx;
        this.exitAfter = exitAfter;
    }

    @Override
    public void run(ApplicationArguments args) {
        StringBuilder out = new StringBuilder("\n===== 정보나루 응답 확인 =====\n");
        if (!(client instanceof HttpLibraryClient http)) {
            out.append("library.provider 가 data4library 가 아니에요 (지금: stub). LIBRARY_PROVIDER=data4library 로 다시 실행해요.\n");
            System.out.println(out);
            exit();
            return;
        }
        LocalDate today = LocalDate.now();
        String isbn = null;

        Map<String, String> loan = new LinkedHashMap<>();
        loan.put("startDt", today.minusDays(30).toString());
        loan.put("endDt", today.toString());
        loan.put("kdc", "8");
        loan.put("pageNo", "2");
        loan.put("pageSize", "3");
        JsonNode loanBody = section(out, http, "/loanItemSrch (최근 30일, 문학, 2쪽)", loan, null);
        if (loanBody != null) {
            List<LibraryClient.LibraryBook> parsed = HttpLibraryClient.books(loanBody, "doc");
            out.append("  → 파서가 읽은 책: ").append(parsed.size()).append("권");
            if (!parsed.isEmpty()) {
                LibraryClient.LibraryBook b = parsed.get(0);
                isbn = b.isbn13();
                out.append(" / 첫 권 ranking=").append(b.ranking()).append(" class_no=").append(b.kdcNo())
                        .append(" loan_count=").append(b.loanCount());
            }
            out.append("\n  → 오류 판정: ").append(String.valueOf(HttpLibraryClient.errorOf(loanBody))).append("\n");
        }
        if (isbn != null) {
            JsonNode rec = section(out, http, "/recommandList (마니아)", Map.of("isbn13", isbn, "type", "mania"), null);
            if (rec != null) out.append("  → 파서가 읽은 책: ").append(HttpLibraryClient.books(rec, "book").size()).append("권\n");
            section(out, http, "/srchDtlList", Map.of("isbn13", isbn), null);
            section(out, http, "/keywordList", Map.of("isbn13", isbn), null);
        }
        JsonNode bad = section(out, http, "/loanItemSrch (일부러 틀린 키)", Map.of("pageSize", "1"), "probe-wrong-key");
        if (bad != null) out.append("  → 오류 판정: ").append(String.valueOf(HttpLibraryClient.errorOf(bad))).append("\n");
        out.append("===== 끝. 위 내용을 그대로 붙여 주면 파서를 맞출게요 =====\n");
        System.out.println(http.maskKey(out.toString()));
        exit();
    }

    private JsonNode section(StringBuilder out, HttpLibraryClient http, String title, Map<String, String> params, String key) {
        out.append("\n--- ").append(title).append(" ---\n");
        try {
            JsonNode body = http.rawForProbe(path(title), params, key);
            if (body == null) {
                out.append("  (빈 응답)\n");
                return null;
            }
            shape(body, "  ", out, 0);
            return body;
        } catch (BookApiException e) {
            out.append("  호출 실패: ").append(e.getMessage()).append("\n");
            return null;
        }
    }

    private static String path(String title) {
        return title.split(" ")[0];
    }

    /** 구조 출력: 배열은 길이와 첫 원소만, 값은 앞 40자만 */
    static void shape(JsonNode n, String indent, StringBuilder out, int depth) {
        if (depth > 6) return;
        if (n.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = n.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                JsonNode v = e.getValue();
                if (e.getKey().toLowerCase().contains("image") || e.getKey().equalsIgnoreCase("authKey")) {
                    out.append(indent).append(e.getKey()).append(": (생략)\n");
                } else if (v.isValueNode()) {
                    out.append(indent).append(e.getKey()).append(": ").append(v.getNodeType().name().toLowerCase())
                            .append(" = ").append(trim(v.asText())).append("\n");
                } else {
                    out.append(indent).append(e.getKey()).append(v.isArray() ? " [" + v.size() + "]" : " {}").append("\n");
                    shape(v, indent + "  ", out, depth + 1);
                }
            }
        } else if (n.isArray() && !n.isEmpty()) {
            out.append(indent).append("[0]\n");
            shape(n.get(0), indent + "  ", out, depth + 1);
        }
    }

    private static String trim(String s) {
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    private void exit() {
        if (exitAfter) {
            int code = org.springframework.boot.SpringApplication.exit(ctx, () -> 0);
            System.exit(code);
        }
    }
}
