package com.bookclub.game.chat.llm;

import com.bookclub.game.affection.Tone;

import java.util.List;

/** 독후감 답장 요청. tones 는 서버가 정한 선택지 말투 3개 (이 순서대로 선택지를 써야 함) */
public record ReflectionPrompt(String heroineCode, String heroineName, String bookTitle, Integer rating,
                               String reflectionText, int affectionLevel, List<Tone> tones) {
}
