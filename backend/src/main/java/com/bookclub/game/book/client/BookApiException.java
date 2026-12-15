package com.bookclub.game.book.client;

/**
 * 외부 도서 API 호출 실패. 메시지에 URL·키를 절대 넣지 않는다
 * (정보나루는 키가 쿼리스트링이라 Spring 기본 예외 메시지를 그대로 로그에 남기면 키가 샌다).
 */
public class BookApiException extends RuntimeException {

    public BookApiException(String message) {
        super(message);
    }
}
