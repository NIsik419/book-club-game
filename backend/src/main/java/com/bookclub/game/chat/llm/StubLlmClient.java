package com.bookclub.game.chat.llm;

import com.bookclub.game.affection.Tone;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** API 키 없이 SSE 흐름을 확인하기 위한 가짜 LLM. 몇 글자씩 끊어서 보냄 */
@Component
@ConditionalOnProperty(name = "llm.provider", havingValue = "stub", matchIfMissing = true)
public class StubLlmClient implements LlmClient {

    private static final List<String> REPLIES = List.of(
            "음, 그 얘기 좀 더 해줄래? 궁금해졌어.",
            "그렇구나! 그럼 다음엔 어떤 책 읽을 거야?",
            "후후, 너랑 얘기하는 거 꽤 재밌는걸.",
            "그 장면 나도 좋아해. 몇 번을 다시 읽었는지 몰라."
    );

    private final long chunkDelayMillis;

    public StubLlmClient() {
        this(30);
    }

    StubLlmClient(long chunkDelayMillis) {
        this.chunkDelayMillis = chunkDelayMillis;
    }

    @Override
    public String stream(LlmRequest request, Consumer<String> onChunk) {
        String reply = REPLIES.get(ThreadLocalRandom.current().nextInt(REPLIES.size()));
        if (request.userMessage() != null && request.userMessage().contains("추천")) {
            reply = "좋아, 내가 아끼는 책 하나 골라줄게. 아래 카드 확인해 봐!";
        }
        for (int i = 0; i < reply.length(); i += 3) {
            onChunk.accept(reply.substring(i, Math.min(reply.length(), i + 3)));
            sleep();
        }
        return reply;
    }

    private static final Map<Tone, String[]> STUB_CHOICES = Map.of(
            Tone.DEEP, new String[]{"그 장면이 오래 남았어. 인물 마음이 와닿더라", "…그렇게까지 생각해 줬구나. 고마워."},
            Tone.QUESTION, new String[]{"너는 어느 부분이 제일 궁금했어?", "좋은 질문이야. 같이 더 찾아보자."},
            Tone.PLAYFUL, new String[]{"솔직히 졸린 부분도 있었어 ㅋㅋ", "푸핫, 정직하네."},
            Tone.PERSONAL, new String[]{"읽다가 내 얘기 같아서 좀 울컥했어", "그랬구나… 말해 줘서 고마워."},
            Tone.CHALLENGE, new String[]{"난 결말이 좀 다르게 읽혔어", "오, 반론이라니. 흥미로운데?"});

    /** 키 없이 독후감 흐름을 끝까지 돌리기 위한 고정 답장 + 선택지 3개 */
    @Override
    public ReflectionReply reflect(ReflectionPrompt prompt) {
        List<ReflectionReply.Line> lines = List.of(
                new ReflectionReply.Line("smile", "『" + prompt.bookTitle() + "』 읽었구나. 감상 잘 읽었어."),
                new ReflectionReply.Line("normal", "그 부분을 짚다니, 꼼꼼히 읽었네."));
        List<ReflectionReply.Choice> choices = prompt.tones().stream()
                .map(t -> new ReflectionReply.Choice(t, STUB_CHOICES.get(t)[0],
                        new ReflectionReply.Line("smile", STUB_CHOICES.get(t)[1])))
                .toList();
        return new ReflectionReply(lines, choices, new ReflectionReply.Quality(1, 1));
    }

    private void sleep() {
        try {
            Thread.sleep(chunkDelayMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
