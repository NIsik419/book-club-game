package com.bookclub.game.chat.llm;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.bookclub.game.affection.Tone;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Gemini(기본 gemini-3.5-flash-lite, 무료 티어) 구현.
 * 채팅은 streamGenerateContent(SSE), 독후감 답장은 JSON 스키마를 건 generateContent 한 번.
 * 호출 간격·429 재시도는 {@link GeminiApi} 가 맡는다. 키는 LlmProperties 안에만 있고 여기서는 찍지 않는다.
 */
public class GeminiLlmClient implements LlmClient {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GeminiLlmClient.class);

    private static final Set<String> EXPRESSIONS = Set.of("normal", "smile", "surprised", "shy", "serious");
    private static final double REFLECT_TEMPERATURE = 0.8;
    private static final double CHAT_TEMPERATURE = 0.9;
    private static final int MAX_OUTPUT_TOKENS = 8192;

    private final GeminiApi api;
    private final PromptBuilder promptBuilder;
    private final ObjectMapper om;

    public GeminiLlmClient(GeminiApi api, PromptBuilder promptBuilder, ObjectMapper om) {
        this.api = api;
        this.promptBuilder = promptBuilder;
        this.om = om;
    }

    @Override
    public String stream(LlmRequest request, Consumer<String> onChunk) {
        ObjectNode body = om.createObjectNode();
        body.putObject("systemInstruction").putArray("parts").addObject().put("text", request.systemPrompt());
        ArrayNode contents = body.putArray("contents");
        boolean seenUser = false;
        for (LlmMessage m : request.history()) {
            boolean user = "user".equals(m.role());
            if (!user && !seenUser) continue; // Gemini 는 user 턴으로 시작해야 함
            seenUser = true;
            addTurn(contents, user ? "user" : "model", m.content());
        }
        addTurn(contents, "user", request.userMessage());
        ObjectNode gen = body.putObject("generationConfig");
        gen.put("temperature", CHAT_TEMPERATURE);
        gen.put("maxOutputTokens", MAX_OUTPUT_TOKENS);

        StringBuilder all = new StringBuilder();
        String finishReason = "";
        try (InputStream in = api.stream(write(body));
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) continue;
                String data = line.substring(5).strip();
                if (data.isEmpty()) continue;
                JsonNode event = om.readTree(data);
                String reason = event.path("candidates").path(0).path("finishReason").asText("");
                if (!reason.isEmpty()) finishReason = reason;
                String text = textOf(event);
                if (!text.isEmpty()) {
                    all.append(text);
                    onChunk.accept(text);
                }
            }
        } catch (IOException e) {
            throw new LlmException("Gemini 스트림을 읽지 못함", e);
        }
        if (all.toString().isBlank()) throw new LlmException("Gemini 가 빈 답을 줌");
        if (finishReason.equals("STOP")) return all.toString();

        // MAX_TOKENS·SAFETY 등이거나 finishReason 없이 연결이 끝남 = 문장 중간일 수 있음.
        // 끝난 문장이 있으면 거기까지만 쓰고(done 이벤트가 화면의 글을 바꿔 줌), 없으면 실패로 알린다
        String reason = finishReason.isEmpty() ? "finishReason 없음" : finishReason;
        String complete = upToLastSentence(all.toString());
        log.warn("Gemini 답장이 끝까지 오지 않음 ({}, {}자 중 {}자 사용)", reason, all.length(), complete.length());
        if (complete.isBlank()) throw new LlmException("Gemini 답장이 문장 중간에 끊김 (" + reason + ")");
        return complete;
    }

    private static final Pattern SENTENCE_END = Pattern.compile("[.?!…。？！][\"'”’」』)]*(?=\\s|$)");

    /** 마지막으로 끝난 문장까지. 끝난 문장이 하나도 없으면 빈 문자열 */
    static String upToLastSentence(String text) {
        Matcher m = SENTENCE_END.matcher(text);
        int end = 0;
        while (m.find()) end = m.end();
        return text.substring(0, end).strip();
    }

    @Override
    public ReflectionReply reflect(ReflectionPrompt prompt) {
        ObjectNode body = om.createObjectNode();
        addTurn(body.putArray("contents"), "user", promptBuilder.reflectionPrompt(prompt));
        ObjectNode gen = body.putObject("generationConfig");
        gen.put("temperature", REFLECT_TEMPERATURE);
        gen.put("maxOutputTokens", MAX_OUTPUT_TOKENS);
        gen.put("responseMimeType", "application/json");
        gen.set("responseSchema", replySchema(prompt.tones().size()));

        String raw = api.generate(write(body));
        try {
            String text = textOf(om.readTree(raw));
            if (text.isBlank()) throw new LlmException("Gemini 가 빈 답을 줌");
            return parseReply(om.readTree(stripFence(text)));
        } catch (IOException e) {
            throw new LlmException("Gemini 답장이 JSON 이 아님", e);
        }
    }

    private static final double EXTRACT_TEMPERATURE = 0.2;

    @Override
    public java.util.Optional<String> generateJson(String prompt, JsonNode schema) {
        ObjectNode body = om.createObjectNode();
        addTurn(body.putArray("contents"), "user", prompt);
        ObjectNode gen = body.putObject("generationConfig");
        gen.put("temperature", EXTRACT_TEMPERATURE);
        gen.put("maxOutputTokens", MAX_OUTPUT_TOKENS);
        gen.put("responseMimeType", "application/json");
        gen.set("responseSchema", schema);

        String raw = api.generate(write(body));
        try {
            String text = textOf(om.readTree(raw));
            if (text.isBlank()) throw new LlmException("Gemini 가 빈 답을 줌");
            return java.util.Optional.of(stripFence(text));
        } catch (IOException e) {
            throw new LlmException("Gemini 답장이 JSON 이 아님", e);
        }
    }

    @Override
    public boolean usesBookCard() {
        return true;
    }

    // ---------- 응답 해석 ----------

    /** candidates[0] 의 텍스트 조각들(생각 조각 제외)을 이음 */
    static String textOf(JsonNode root) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : root.path("candidates").path(0).path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) sb.append(part.path("text").asText(""));
        }
        return sb.toString();
    }

    /** 모델 JSON → ReflectionReply. tone 은 소문자 문자열, quality 는 0~2 정수 하나(두 칸에 같은 값) */
    static ReflectionReply parseReply(JsonNode j) {
        List<ReflectionReply.Line> lines = new ArrayList<>();
        for (JsonNode l : j.path("lines")) lines.add(line(l));
        List<ReflectionReply.Choice> choices = new ArrayList<>();
        for (JsonNode c : j.path("choices")) {
            Tone tone;
            try {
                tone = Tone.valueOf(c.path("tone").asText("").strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new LlmException("알 수 없는 tone");
            }
            choices.add(new ReflectionReply.Choice(tone, c.path("text").asText("").strip(), line(c.path("reaction"))));
        }
        int q = Math.max(0, Math.min(2, j.path("quality").asInt(1)));
        return new ReflectionReply(lines, choices, new ReflectionReply.Quality(q, q));
    }

    private static ReflectionReply.Line line(JsonNode l) {
        String expr = l.path("expr").asText("normal").strip().toLowerCase(Locale.ROOT);
        return new ReflectionReply.Line(EXPRESSIONS.contains(expr) ? expr : "normal", l.path("text").asText("").strip());
    }

    private static String stripFence(String s) {
        String t = s.strip();
        if (t.startsWith("```")) {
            t = t.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        return t;
    }

    // ---------- 요청 만들기 ----------

    private void addTurn(ArrayNode contents, String role, String text) {
        ObjectNode turn = contents.addObject();
        turn.put("role", role);
        turn.putArray("parts").addObject().put("text", text);
    }

    private String write(ObjectNode body) {
        try {
            return om.writeValueAsString(body);
        } catch (IOException e) {
            throw new LlmException("요청 JSON 을 만들지 못함", e);
        }
    }

    private ObjectNode replySchema(int choiceCount) {
        ObjectNode line = obj();
        props(line).set("expr", enumString(EXPRESSIONS.stream().sorted().toList()));
        props(line).set("text", string());
        required(line, "expr", "text");

        ObjectNode choice = obj();
        props(choice).set("tone", enumString(java.util.Arrays.stream(Tone.values()).map(t -> t.name().toLowerCase(Locale.ROOT)).toList()));
        props(choice).set("text", string());
        props(choice).set("reaction", line.deepCopy());
        required(choice, "tone", "text", "reaction");

        ObjectNode root = obj();
        ObjectNode lines = array(line);
        lines.put("minItems", 2).put("maxItems", 4);
        ObjectNode choices = array(choice);
        choices.put("minItems", choiceCount).put("maxItems", choiceCount);
        props(root).set("lines", lines);
        props(root).set("stance", string());
        props(root).set("choices", choices);
        props(root).set("quality", om.createObjectNode().put("type", "INTEGER"));
        required(root, "lines", "stance", "choices", "quality");
        return root;
    }

    private ObjectNode obj() {
        ObjectNode o = om.createObjectNode();
        o.put("type", "OBJECT");
        o.putObject("properties");
        return o;
    }

    private ObjectNode props(ObjectNode o) {
        return (ObjectNode) o.get("properties");
    }

    private ObjectNode string() {
        return om.createObjectNode().put("type", "STRING");
    }

    private ObjectNode enumString(List<String> values) {
        ObjectNode s = string();
        ArrayNode e = s.putArray("enum");
        values.forEach(e::add);
        return s;
    }

    private ObjectNode array(ObjectNode items) {
        ObjectNode a = om.createObjectNode();
        a.put("type", "ARRAY");
        a.set("items", items);
        return a;
    }

    private void required(ObjectNode o, String... names) {
        ArrayNode r = o.putArray("required");
        for (String n : names) r.add(n);
    }
}
