package com.bookclub.game.book.card;

/**
 * 프롬프트에 붙이는 짧은 책 카드. 출처 문서에서 줄거리·인물 부분만 잘라 온 것.
 * 정보나루 데이터(bookImageURL 포함)는 여기에 넣지 않는다 — 저장·AI 입력 금지.
 *
 * @param source     출처 이름 (예: 위키백과)
 * @param title      출처 문서 제목
 * @param url        출처 문서 주소 (프롬프트에는 안 넣고 로그·디버그용)
 * @param intro      개요 (비어 있을 수 있음)
 * @param plot       줄거리 발췌. 결말이 들어 있을 수 있음
 * @param characters 등장인물 발췌
 */
public record BookCard(String source, String title, String url, String intro, String plot, String characters) {

    public boolean hasDetail() {
        return !isBlank(plot) || !isBlank(characters);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
