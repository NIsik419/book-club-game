package com.bookclub.game.book.library;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 도서관 정보나루 추상화 (추천 후보·인기·장르 판별용). 키는 LIBRARY_API_KEY.
 * library.provider=stub (기본) → {@link StubLibraryClient}, library.provider=data4library → {@link HttpLibraryClient},
 * library.provider=db → 미리 받아 둔 데이터를 DB 에서 읽음 (db 패키지)
 * <p>
 * 이용 조건: 정보나루 bookImageURL 은 비영리 서비스 화면 표시만 허용되고 저장·재배포·AI 입력이 금지라서
 * 이 인터페이스의 어떤 레코드에도 이미지 URL 을 싣지 않는다. 표지는 카카오 thumbnail 을 쓴다.
 */
public interface LibraryClient {

    /** 인기대출도서. kdc 는 대분류 한 자리("8" 문학 등), null 이면 전체 */
    List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageSize);

    /** 인기대출도서 n쪽째(1부터). 순위 101~300 같은 "덜 메이저한" 구간을 가져올 때 씀 */
    default List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageNo, int pageSize) {
        return pageNo <= 1 ? popularLoans(from, to, kdc, pageSize) : List.of();
    }

    /** 마니아/다독자 추천도서. isbn13 은 최대 5개. 취향 점수 추천의 후보로 씀 */
    List<LibraryBook> recommendations(List<String> isbn13s, RecommendType type);

    /** 도서 상세: 책소개 + KDC 분류. 카카오에 없는 장르 판별에 씀 */
    Optional<LibraryDetail> detail(String isbn13);

    /** 도서 키워드(가중치 포함). KDC 로 안 나뉘는 추리·SF 같은 장르 판별과 취향 매칭에 씀 */
    List<LibraryKeyword> keywords(String isbn13);

    enum RecommendType {
        MANIA("mania"), READER("reader");

        private final String param;

        RecommendType(String param) {
            this.param = param;
        }

        public String param() {
            return param;
        }
    }

    record LibraryBook(String isbn13, String title, String author, String publisher, String publicationYear,
                       String kdcNo, String kdcName, Integer loanCount, Integer ranking) {
    }

    record LibraryDetail(String isbn13, String kdcNo, String kdcName, String description) {
    }

    record LibraryKeyword(String word, double weight) {
    }
}
