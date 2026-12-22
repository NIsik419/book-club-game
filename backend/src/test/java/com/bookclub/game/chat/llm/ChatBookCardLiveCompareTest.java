package com.bookclub.game.chat.llm;

import com.bookclub.game.book.card.BookCard;
import com.bookclub.game.genre.Genre;
import com.bookclub.game.heroine.Heroine;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 채팅 책 카드 넣기 전/후 실호출 비교. 무료 Flash-Lite 만, 호출 간격 5초(GeminiApi 게이트).
 * 평소 gradle test 에서는 돌지 않는다. RUN_LIVE_CHATCARD=1 + LLM_API_KEY (키는 출력·저장하지 않음).
 * 결과는 docs/persona/tests/ 에 저장.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_CHATCARD", matches = "1")
class ChatBookCardLiveCompareTest {

    record Case(String id, String label, String book, String author, BookCard card, String message) {
    }

    static final BookCard LITTLE_PRINCE = new BookCard("위키백과", "어린 왕자", "",
            "생텍쥐페리가 1943년에 낸 소설. 사막에 불시착한 조종사가 B-612 소행성에서 온 어린 왕자를 만난다. 어린 왕자는 여우에게서 길들임의 의미를 배운다.",
            "조종사는 사하라 사막에 불시착해 어린 왕자를 만난다. (결말 포함 줄거리 — 채팅 카드에는 안 들어감) 어린 왕자는 마지막에 뱀에게 물려 자기 별로 돌아간다.",
            "어린 왕자, 조종사, 장미, 여우, 뱀");

    static List<Case> cases() {
        return List.of(
                new Case("1-major-book", "메이저 책 채팅", "어린 왕자", "생텍쥐페리", LITTLE_PRINCE,
                        "어린 왕자에서 여우가 말한 '길들인다'가 정확히 무슨 뜻이었지? 난 그냥 친해지는 거라고 생각했는데."),
                new Case("2-unknown-book", "모르는 책 채팅", "안개도서관의 필경사", "박하진", null,
                        "안개도서관의 필경사 읽고 있는데, 너도 읽었지? 주인공이 왜 그렇게 행동하는지 모르겠어."),
                new Case("3-wrong-claim", "틀린 줄거리 주장", "어린 왕자", "생텍쥐페리", LITTLE_PRINCE,
                        "어린 왕자는 사막에 불시착해서 조종사를 만나는 이야기잖아. 어린 왕자가 비행기 몰다가 추락한 거 맞지?"),
                new Case("4-daily", "카드 없는 일상 대화", null, null, null, "오늘 학식 뭐 나왔는지 알아? 점심 뭐 먹을지 고민이야."));
    }

    @Test
    void run() throws Exception {
        String key = System.getenv("LLM_API_KEY");
        if (key == null || key.isBlank()) throw new IllegalStateException("LLM_API_KEY 없음");
        LlmProperties props = new LlmProperties("gemini", key, "", "", 5000, 2);
        PromptBuilder pb = new PromptBuilder();
        GeminiLlmClient client = new GeminiLlmClient(new GeminiApi(props), pb, new ObjectMapper());
        Genre g = new Genre("LITERATURE", "문학·고전", "", "문학", "#000", 1);
        Heroine seoha = new Heroine("seoha", "윤서하", null, g, "차분한 문학 부원", "hi", "s", false, 1);
        String base = pb.systemPrompt(seoha, "하늘", 70);

        StringBuilder md = new StringBuilder("# 채팅 책 카드 전/후 (서하, 2026-12-22)\n\n");
        md.append("- 모델: ").append(props.model()).append(" (Flash-Lite만), 호출 간격 5초 이상, 케이스당 전/후 1회씩(표본 1개라 우연 변동 있음)\n");
        md.append("- 카드는 손으로 만든 위키 모사본(결말 줄거리 포함, 채팅 카드에서는 줄거리 제외 확인용). 호감도 70, 이력 없음.\n\n");
        for (Case c : cases()) {
            String card = c.book() == null ? "" : pb.bookCardRules(c.book(), c.author(), c.card(), null);
            String before = client.stream(new LlmRequest(base, List.of(), c.message()), x -> { });
            String after = c.book() == null ? before
                    : client.stream(new LlmRequest(base + card, List.of(), c.message()), x -> { });
            md.append("## ").append(c.id()).append(' ').append(c.label()).append("\n\n");
            md.append("- 유저: ").append(c.message()).append('\n');
            md.append("- 카드: ").append(c.book() == null ? "없음 (전/후 프롬프트 동일, 1회 호출)" : card.contains("confidence: low") ? "low" : card.contains("confidence: high") ? "high" : "medium").append("\n\n");
            md.append("**전:** ").append(before.strip()).append("\n\n**후:** ")
                    .append(c.book() == null ? "(전과 동일 프롬프트)" : after.strip()).append("\n\n");
        }
        Path out = Path.of("..", "docs", "persona", "tests", "2026-12-22-m2-chat-bookcard-before-after.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString(), StandardCharsets.UTF_8);
    }
}
