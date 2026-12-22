package com.bookclub.game.chat.llm;

import com.bookclub.game.book.card.BookCard;
import com.bookclub.game.book.card.WikipediaBookCardSource;
import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.book.client.KakaoBookClient;
import com.bookclub.game.book.debate.DebateCard;
import com.bookclub.game.book.debate.DebateCardGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * 앵커·개념 시범 5권 (z2 와 같은 책·독후감) + 앵커 있음/없음 답장 비교. 무료 Flash-Lite 만.
 * RUN_LIVE_ANCHOR=1 + LLM_API_KEY + KAKAO_REST_KEY (키는 출력·저장하지 않음). 카드 파일이 있으면 다시 만들지 않는다.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_ANCHOR", matches = "1")
class AnchorCardLivePilotTest {

    final ObjectMapper om = new ObjectMapper();
    int calls;

    @Test
    void run() throws Exception {
        LlmProperties props = new LlmProperties("gemini", System.getenv("LLM_API_KEY"), "", "", 5000, 2);
        if (!props.hasKey()) throw new IllegalStateException("LLM_API_KEY 없음");
        KakaoBookClient kakao = new KakaoBookClient("https://dapi.kakao.com", System.getenv("KAKAO_REST_KEY"));
        WikipediaBookCardSource wiki = new WikipediaBookCardSource("https://ko.wikipedia.org", om);
        PromptBuilder pb = new PromptBuilder();
        GeminiLlmClient client = new GeminiLlmClient(new GeminiApi(props), pb, om);

        Path dir = Path.of("..", "docs", "persona", "tests", "2026-12-22-m2-anchors");
        Files.createDirectories(dir);
        StringBuilder table = new StringBuilder("# 앵커·개념 시범 5권 (" + props.model() + ")\n\n");
        StringBuilder compare = new StringBuilder("# 독후감 답장: 앵커 없음 / 있음 (케이스당 1회씩, 표본 1개)\n\n");

        boolean onOnly = "1".equals(System.getenv("PILOT_ON_ONLY")); // 저장된 raw 로 "앵커 있음" 답장만 다시 (z2c)
        String suffix = onOnly ? "-z2c" : System.getenv("PILOT_ONLY") == null ? "" : "-rerun";

        for (DebateCardLivePilotTest.Pilot p : DebateCardLivePilotTest.PILOTS) {
            String only = System.getenv("PILOT_ONLY"); // 예: "4-how-to-lie" → 결과는 *-rerun.md
            if (only != null && !only.contains(p.id())) continue;
            String[] name = p.author().split(" ");
            BookInfo book = kakao.search(p.title()).stream()
                    .filter(b -> b.author() != null && b.author().contains(name[name.length - 1]))
                    .findFirst().orElse(null);
            String isbn = book == null ? "none-" + p.id() : book.isbn13();
            String description = book == null ? null : book.description();
            BookCard card = null;
            BookCard source = null;
            for (int attempt = 0; ; attempt++) {
                try {
                    source = wiki.findForDebate(p.title(), p.author()).orElse(null);
                    card = wiki.find(p.title(), p.author()).orElse(null);
                    if (card != null || source == null) break;
                    wiki = new WikipediaBookCardSource("https://ko.wikipedia.org", om); // 실패가 캐시됐을 수 있음
                } catch (java.io.UncheckedIOException e) {
                    if (attempt >= 3) throw e;
                }
                if (attempt >= 3) throw new IllegalStateException("위키 조회 실패: " + p.id());
                Thread.sleep(60_000);
            }
            Map<String, String> materials = DebateCardGenerator.materials(source, description);

            Path file = dir.resolve(p.id() + "-" + isbn + ".json");
            JsonNode raw = null;
            if (Files.exists(file)) {
                raw = om.readTree(Files.readString(file)).path("raw");
            } else if (!materials.isEmpty()) {
                calls++;
                raw = om.readTree(client.generateJson(DebateCardGenerator.prompt(p.title(), p.author(), materials),
                        DebateCardGenerator.schema(om)).orElseThrow());
            }
            java.util.List<String> dropped = new java.util.ArrayList<>();
            DebateCard full = raw == null ? null : DebateCardGenerator.parse(raw, materials, dropped::add);
            if (full != null && !onOnly) {
                Files.writeString(file, om.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of("raw", raw, "card", full)));
            }
            DebateCard anchors = full == null ? null : full.only(false, true);

            table.append("## ").append(p.id()).append(" 『").append(p.title()).append("』 ").append(p.kind()).append("\n\n");
            table.append("- ISBN ").append(isbn).append(", 자료 글자 수: ")
                    .append(materials.entrySet().stream().map(e -> e.getKey() + " " + e.getValue().length()).toList())
                    .append("\n- 분류 ").append(full == null ? "-" : full.bookType()).append(", 남은 앵커/모델이 낸 수 ")
                    .append(anchors == null ? 0 : anchors.anchors().size()).append('/')
                    .append(raw == null ? 0 : raw.path("anchors").size()).append("\n\n");
            table.append("| 종류 | 등급 | 앵커·개념 | 근거 | 출처 | 채팅 |\n|---|---|---|---|---|---|\n");
            if (anchors != null) {
                for (DebateCard.Anchor a : anchors.anchors()) {
                    table.append("| ").append(a.kind()).append(" | ")
                            .append(switch (a.spoiler()) { case NONE -> "초반"; case MID -> "중반"; case ENDING -> "결말"; })
                            .append(" | ").append(cell(a.claim().text())).append(" | ").append(cell(a.claim().evidence()))
                            .append(" | ").append(a.claim().source()).append(" | ")
                            .append(a.spoiler() == DebateCard.Spoiler.ENDING ? "제외" : "포함").append(" |\n");
                }
            }
            table.append('\n');
            dropped.forEach(r -> table.append("- 버림: ").append(r).append('\n'));
            table.append('\n');

            compare.append("## ").append(p.id()).append(" 『").append(p.title()).append("』 (").append(p.kind()).append(", ")
                    .append(p.heroineName()).append(")\n\n- 독후감: ").append(p.reflection()).append("\n\n");
            for (boolean on : onOnly ? new boolean[]{true} : new boolean[]{false, true}) {
                compare.append("**").append(on ? "앵커 있음" : "앵커 없음").append("**\n\n");
                try {
                    calls++;
                    ReflectionReply r = client.reflect(new ReflectionPrompt(p.heroine(), p.heroineName(), p.genre(), "하늘",
                            p.title(), p.author(), 4, p.reflection(), 1, DebateCardLivePilotTest.TONES, card, description,
                            on ? anchors : null));
                    r.lines().forEach(l -> compare.append("> ").append(l.text()).append("  \n"));
                    compare.append("\n선택지·반응: ").append(String.join(" / ",
                            r.choices().stream().map(c -> c.text() + " → " + c.reaction().text()).toList())).append("\n\n");
                } catch (RuntimeException e) {
                    compare.append("(실패: ").append(e.getClass().getSimpleName()).append(")\n\n");
                }
            }
            Files.writeString(dir.resolve("cards" + suffix + ".md"), table.toString(), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("replies" + suffix + ".md"), compare.toString(), StandardCharsets.UTF_8);
        }
        table.append("이번 실행의 Flash-Lite 호출 수(재시도 제외): ").append(calls).append('\n');
        Files.writeString(dir.resolve("cards" + suffix + ".md"), table.toString(), StandardCharsets.UTF_8);
    }

    private static String cell(String s) {
        return s.replace("|", "/");
    }
}
