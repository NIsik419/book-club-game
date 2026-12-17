package com.bookclub.game.book.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * API 키 없이 돌리기 위한 가짜 도서 검색. 장르마다 2권 이상씩 샘플을 둠.
 * ISBN 은 979000000xxxx 형태의 가짜 값. categoryName 은 (옛 알라딘 형식) 접두사 매핑 시드와 맞춰 둠.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "book.provider", havingValue = "stub", matchIfMissing = true)
public class StubBookClient implements BookSearchClient {

    public StubBookClient() {
        log.warn("책 검색: stub (샘플 책만 나옴). 카카오를 쓰려면 backend/.env 에 BOOK_PROVIDER=kakao 와 KAKAO_REST_KEY 를 넣어요. "
                + "넣었는데도 이 줄이 보이면 .env 를 못 읽은 것 (실행 폴더: {})", System.getProperty("user.dir"));
    }

    private static final List<BookInfo> BOOKS = List.of(
            book("9790000000011", "데미안", "헤르만 헤세", "국내도서>소설/시/희곡>독일소설"),
            book("9790000000012", "이방인", "알베르 카뮈", "국내도서>소설/시/희곡>프랑스소설"),
            book("9790000000013", "논어", "공자", "국내도서>고전>동양고전문학"),
            book("9790000000021", "셜록 홈즈 전집 1", "아서 코난 도일", "국내도서>소설/시/희곡>추리/미스터리소설>영미 추리/미스터리소설"),
            book("9790000000022", "그리고 아무도 없었다", "애거사 크리스티", "국내도서>소설/시/희곡>추리/미스터리소설>영미 추리/미스터리소설"),
            book("9790000000023", "용의자 X의 헌신", "히가시노 게이고", "국내도서>소설/시/희곡>추리/미스터리소설>일본 추리/미스터리소설"),
            book("9790000000031", "삼체", "류츠신", "국내도서>소설/시/희곡>과학소설(SF)>외국 과학소설"),
            book("9790000000032", "우리가 빛의 속도로 갈 수 없다면", "김초엽", "국내도서>소설/시/희곡>과학소설(SF)>한국 과학소설"),
            book("9790000000033", "반지의 제왕 1", "J.R.R. 톨킨", "국내도서>소설/시/희곡>판타지/환상문학>외국판타지/환상소설"),
            book("9790000000041", "보통의 존재", "이석원", "국내도서>에세이>한국에세이"),
            book("9790000000042", "서른 즈음의 시", "샘플 시인", "국내도서>소설/시/희곡>시>한국시"),
            book("9790000000043", "빛의 한가운데 에세이", "샘플 작가", "국내도서>에세이>사진/그림 에세이"),
            book("9790000000051", "코스모스", "칼 세이건", "국내도서>과학>천문학>천문학 일반"),
            book("9790000000052", "사피엔스", "유발 하라리", "국내도서>인문학>인문 일반"),
            book("9790000000053", "이기적 유전자", "리처드 도킨스", "국내도서>과학>생명과학>생명과학 일반"),
            book("9790000000061", "총, 균, 쇠", "재레드 다이아몬드", "국내도서>역사>세계사>세계사 일반"),
            book("9790000000062", "서양미술사", "E.H. 곰브리치", "국내도서>예술/대중문화>미술>미술사"),
            book("9790000000071", "샘플 라이트노벨 1권", "샘플 작가", "국내도서>만화>라이트 노벨>라이트 노벨 일반"),
            book("9790000000072", "샘플 판타지 만화 1권", "샘플 작가", "국내도서>만화>판타지만화"),
            book("9790000000073", "귀멸의 칼날 1", "고토게 코요하루", "국내도서>만화>소년만화"),
            book("9790000000081", "부의 추월차선", "엠제이 드마코", "국내도서>경제경영>재테크/투자>재테크/투자 일반"),
            book("9790000000082", "아주 작은 습관의 힘", "제임스 클리어", "국내도서>자기계발>성공>성공학"),
            book("9790000000091", "샘플 요리책", "샘플 작가", "국내도서>요리/살림>집밥")
    );

    private static BookInfo book(String isbn, String title, String author, String category) {
        return new BookInfo(isbn, title, author, "샘플출판사", null, category, "2020-01-01",
                "스텁 모드 샘플 책이에요. 실제 정보는 BOOK_PROVIDER=kakao 로 바꾸면 카카오 책 검색에서 가져와요.");
    }

    @Override
    public BookSearchPage searchPage(String query, int page) {
        int p = BookSearchClient.clampPage(page);
        if (query == null || query.isBlank()) return new BookSearchPage(List.of(), p, true);
        String q = query.toLowerCase(Locale.ROOT).strip();
        List<BookInfo> matched = BOOKS.stream()
                .filter(b -> b.title().toLowerCase(Locale.ROOT).contains(q)
                        || b.author().toLowerCase(Locale.ROOT).contains(q)
                        || b.categoryName().toLowerCase(Locale.ROOT).contains(q))
                .toList();
        int from = (p - 1) * PAGE_SIZE;
        if (from >= matched.size()) {
            return new BookSearchPage(List.of(), p, true);
        }
        int to = Math.min(matched.size(), from + PAGE_SIZE);
        boolean isEnd = to >= matched.size() || p >= MAX_PAGE;
        return new BookSearchPage(matched.subList(from, to), p, isEnd);
    }

    @Override
    public Optional<BookInfo> lookup(String isbn13) {
        return BOOKS.stream().filter(b -> b.isbn13().equals(isbn13)).findFirst();
    }
}
