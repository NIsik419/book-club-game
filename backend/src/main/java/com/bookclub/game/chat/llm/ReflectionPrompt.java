package com.bookclub.game.chat.llm;

import com.bookclub.game.affection.Tone;
import com.bookclub.game.book.card.BookCard;
import com.bookclub.game.book.debate.DebateCard;

import java.util.List;

/**
 * 독후감 답장 요청. tones 는 서버가 정한 선택지 말투 3개 (이 순서대로 선택지를 써야 함).
 *
 * @param bookCard        위키백과 등에서 가져온 책 카드. 없으면 null
 * @param bookDescription 서점 API 의 책 소개글(출판사 제공). 없으면 null. 정보나루 데이터는 아님
 * @param debateCard      ISBN 별로 만들어 둔 토론거리. 없으면 null
 */
public record ReflectionPrompt(String heroineCode, String heroineName, String genreName, String nickname,
                               String bookTitle, String bookAuthor, Integer rating, String reflectionText,
                               int affectionLevel, List<Tone> tones, BookCard bookCard, String bookDescription,
                               DebateCard debateCard) {

    public ReflectionPrompt(String heroineCode, String heroineName, String genreName, String nickname,
                            String bookTitle, String bookAuthor, Integer rating, String reflectionText,
                            int affectionLevel, List<Tone> tones, BookCard bookCard, String bookDescription) {
        this(heroineCode, heroineName, genreName, nickname, bookTitle, bookAuthor, rating, reflectionText,
                affectionLevel, tones, bookCard, bookDescription, null);
    }
}
