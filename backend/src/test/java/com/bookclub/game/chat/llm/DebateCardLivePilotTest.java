package com.bookclub.game.chat.llm;

import com.bookclub.game.affection.Tone;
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
import java.util.List;
import java.util.Map;

/**
 * 토론거리 시범 5권 생성 + 있음/없음 답장 비교. 무료 Flash-Lite 만, 호출 간격 5초.
 * 평소 gradle test 에서는 돌지 않는다. RUN_LIVE_DEBATE=1 + LLM_API_KEY + KAKAO_REST_KEY (키는 출력·저장하지 않음).
 * 이미 만든 카드 파일이 있으면 다시 만들지 않는다 (ISBN 당 한 번).
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_DEBATE", matches = "1")
class DebateCardLivePilotTest {

    record Pilot(String id, String kind, String title, String author, String heroine, String heroineName,
                 String genre, String reflection) {
    }

    static final List<Pilot> PILOTS = List.of(
            new Pilot("1-demian", "소설", "데미안", "헤르만 헤세", "seoha", "윤서하", "문학·고전",
                    "싱클레어가 데미안한테 너무 끌려다니는 것 같았어. 알을 깨고 나온다는 것도 결국 데미안이 정해 준 길 아니야?"),
            new Pilot("2-animal-farm", "소설", "동물 농장", "조지 오웰", "seoha", "윤서하", "문학·고전",
                    "나폴레옹만 나쁜 놈인 이야기 같았어. 스노볼이 계속 있었으면 농장은 잘 굴러갔을 거야."),
            new Pilot("3-fullmetal", "만화", "강철의 연금술사", "아라카와 히로무", "otaku", "(가칭) 오타쿠 부원", "만화·라노벨·웹소설",
                    "형제가 어머니를 살리려고 인체연성한 게 너무 이해됐어. 등가교환이라는 말이 계속 남아. 근데 알폰스는 그때 몸은 멀쩡하고 팔 하나만 잃었지?"),
            new Pilot("4-how-to-lie", "비문학", "새빨간 거짓말, 통계", "대럴 허프", "soeun", "백소은", "인문·과학",
                    "평균이라는 말에 속기 쉽다는 건 알겠는데, 그럼 통계는 그냥 안 믿는 게 낫지 않아?"),
            new Pilot("5-fermat", "비문학", "페르마의 마지막 정리", "사이먼 싱", "soeun", "백소은", "인문·과학",
                    "350년 넘게 문제 하나에 매달린 게 솔직히 낭비 같기도 했어. 증명해도 당장 쓸모는 없잖아."));

    static final List<Tone> TONES = List.of(Tone.DEEP, Tone.QUESTION, Tone.PLAYFUL);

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

        Path dir = Path.of("..", "docs", "persona", "tests", "2026-12-22-m2-debate-axes");
        Files.createDirectories(dir);
        StringBuilder table = new StringBuilder("# 토론거리 시범 5권 (" + props.model() + ")\n\n");
        StringBuilder compare = new StringBuilder("# 독후감 답장: 토론거리 없음 / 있음 (케이스당 1회씩, 표본 1개)\n\n");

        String only = System.getenv("PILOT_ONLY"); // 예: "2-animal-farm,3-fullmetal" → 결과는 *-rerun.md
        String suffix = only == null ? "" : "-rerun";
        for (Pilot p : PILOTS) {
            if (only != null && !only.contains(p.id())) continue;
            BookInfo book = kakao.search(p.title()).stream()
                    .filter(b -> b.author() != null && b.author().contains(p.author().split(" ")[p.author().split(" ").length - 1]))
                    .findFirst().orElse(null);
            String isbn = book == null ? "none-" + p.id() : book.isbn13();
            String description = book == null ? null : book.description();
            Map<String, String> materials = DebateCardGenerator.materials(debateSource(wiki, p), description);
            BookCard card = wiki.find(p.title(), p.author()).orElse(null);
            for (int attempt = 0; card == null && materials.containsKey("개요") && attempt < 4; attempt++) {
                Thread.sleep(90_000);
                card = wiki.find(p.title(), p.author()).orElse(null);
                if (card == null) wiki = new WikipediaBookCardSource("https://ko.wikipedia.org", om); // "없음" 캐시 버림
            }
            if (card == null && materials.containsKey("개요")) throw new IllegalStateException("답장용 위키 카드 조회 실패: " + p.id());

            Path file = dir.resolve(p.id() + "-" + isbn + ".json");
            JsonNode raw = null;
            if (Files.exists(file)) {
                raw = om.readTree(Files.readString(file)).path("raw");
            } else if (!materials.isEmpty()) {
                calls++;
                raw = om.readTree(client.generateJson(DebateCardGenerator.prompt(p.title(), p.author(), materials),
                        DebateCardGenerator.schema(om)).orElseThrow());
            }
            DebateCard debate = raw == null ? null : DebateCardGenerator.parse(raw, materials);
            if (raw != null) {
                Files.writeString(file, om.writerWithDefaultPrettyPrinter().writeValueAsString(
                        Map.of("isbn13", isbn, "raw", raw, "card", debate)), StandardCharsets.UTF_8);
            }
            row(table, p, isbn, book, card, materials, raw, debate);

            compare.append("## ").append(p.id()).append(" 『").append(p.title()).append("』 (").append(p.kind()).append(", ")
                    .append(p.heroineName()).append(")\n\n- 독후감: ").append(p.reflection()).append("\n\n");
            for (DebateCard d : new DebateCard[]{null, debate}) {
                ReflectionPrompt prompt = new ReflectionPrompt(p.heroine(), p.heroineName(), p.genre(), "하늘",
                        p.title(), p.author(), 4, p.reflection(), 2, TONES, card, description, d);
                calls++;
                compare.append(d == null ? "**없음**\n\n" : "**있음**\n\n");
                try {
                    ReflectionReply r = client.reflect(prompt);
                    r.lines().forEach(l -> compare.append("> ").append(l.text()).append("  \n"));
                    compare.append("\n선택지: ").append(String.join(" / ", r.choices().stream().map(ReflectionReply.Choice::text).toList())).append("\n\n");
                } catch (RuntimeException e) {
                    compare.append("(실패: ").append(e.getMessage()).append(")\n\n");
                }
            }
            Files.writeString(dir.resolve("cards" + suffix + ".md"), table.toString(), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("replies" + suffix + ".md"), compare.toString(), StandardCharsets.UTF_8);
        }
        table.append("\n이번 실행의 Flash-Lite 호출 수: ").append(calls).append('\n');
        Files.writeString(dir.resolve("cards" + suffix + ".md"), table.toString(), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("replies" + suffix + ".md"), compare.toString(), StandardCharsets.UTF_8);
    }

    /** 위키백과는 429 를 자주 줘서 1분 쉬고 몇 번 더 */
    private static BookCard debateSource(WikipediaBookCardSource wiki, Pilot p) throws InterruptedException {
        for (int attempt = 0; ; attempt++) {
            try {
                return wiki.findForDebate(p.title(), p.author()).orElse(null);
            } catch (java.io.UncheckedIOException e) {
                if (attempt >= 3) throw e;
                Thread.sleep(60_000);
            }
        }
    }

    private static void row(StringBuilder t, Pilot p, String isbn, BookInfo book, BookCard card,
                            Map<String, String> materials, JsonNode raw, DebateCard d) {
        t.append("## ").append(p.id()).append(" 『").append(p.title()).append("』 ").append(p.kind()).append("\n\n");
        t.append("- ISBN ").append(isbn).append(", 서점 판본: ").append(book == null ? "못 찾음" : book.title()).append('\n');
        t.append("- 위키 카드: ").append(card == null ? "없음" : card.title()).append(", 자료 글자 수: ")
                .append(materials.entrySet().stream().map(e -> e.getKey() + " " + e.getValue().length()).toList()).append('\n');
        if (d == null) {
            t.append("- 생성 안 함 (자료 없음)\n\n");
            return;
        }
        t.append("- 남은 수/모델이 낸 수: 축 ").append(d.axes().size()).append('/').append(raw.path("axes").size())
                .append(", 앵커 ").append(d.anchors().size()).append('/').append(raw.path("anchors").size())
                .append(", 오해 ").append(d.misreadings().size()).append('/').append(raw.path("misreadings").size())
                .append(", 주제 ").append(d.themes().size()).append('/').append(raw.path("themes").size()).append("\n\n");
        t.append("| 축 질문 | 한쪽 주장 — 근거 [출처] | 다른 쪽 주장 — 근거 [출처] | 스포 |\n|---|---|---|---|\n");
        for (DebateCard.Axis a : d.axes()) {
            t.append("| ").append(cell(a.question())).append(" | ").append(claim(a.pro())).append(" | ").append(claim(a.con()))
                    .append(" | ").append(a.spoiler()).append(" |\n");
        }
        t.append('\n');
        d.anchors().forEach(a -> t.append("- 앵커(").append(a.kind()).append(", ").append(a.spoiler()).append(") ").append(claim(a.claim())).append('\n'));
        d.misreadings().forEach(m -> t.append("- 오해(").append(m.spoiler()).append(") ").append(m.misreading()).append(" → ").append(claim(m.correction())).append('\n'));
        d.themes().forEach(c -> t.append("- 주제 ").append(claim(c)).append('\n'));
        t.append('\n');
    }

    private static String claim(DebateCard.Claim c) {
        return cell(c.text()) + " — \"" + cell(c.evidence()) + "\" [" + c.source() + "]";
    }

    private static String cell(String s) {
        return s.replace("|", "/");
    }
}
