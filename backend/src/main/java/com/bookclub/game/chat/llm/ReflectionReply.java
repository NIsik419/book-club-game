package com.bookclub.game.chat.llm;

import com.bookclub.game.affection.Tone;

import java.util.List;

/**
 * 독후감 답장의 구조화 출력. 호감도 숫자는 없음 — 점수는 서버만 계산한다.
 * quality 는 0~2 로 묶여 Q 를 ±20% 까지만 움직임.
 */
public record ReflectionReply(List<Line> lines, List<Choice> choices, Quality quality) {

    public record Line(String expr, String text) {
    }

    public record Choice(Tone tone, String text, Line reaction) {
    }

    public record Quality(int specific, int onBook) {
    }
}
