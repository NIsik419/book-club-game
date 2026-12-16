package com.bookclub.game.book.library;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 키 없이 돌리기 위한 가짜 정보나루. 인기대출은 스텁 도서 샘플을 돌려주고, 상세·키워드는 비어 있음 */
@Component
@ConditionalOnProperty(name = "library.provider", havingValue = "stub", matchIfMissing = true)
public class StubLibraryClient implements LibraryClient {

    private static final List<LibraryBook> POPULAR = List.of(
            new LibraryBook("9790000000011", "데미안", "헤르만 헤세", "샘플출판사", "2020", "853", "독일 소설", 120, 1),
            new LibraryBook("9790000000021", "셜록 홈즈 전집 1", "아서 코난 도일", "샘플출판사", "2020", "843", "영미 소설", 110, 2),
            new LibraryBook("9790000000031", "삼체", "류츠신", "샘플출판사", "2020", "823", "중국 소설", 100, 3),
            new LibraryBook("9790000000051", "코스모스", "칼 세이건", "샘플출판사", "2020", "440", "천문학", 90, 4),
            new LibraryBook("9790000000061", "총, 균, 쇠", "재레드 다이아몬드", "샘플출판사", "2020", "909", "세계사", 80, 5));

    @Override
    public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageSize) {
        return POPULAR.stream().limit(Math.max(0, pageSize)).toList();
    }

    @Override
    public List<LibraryBook> popularLoans(LocalDate from, LocalDate to, String kdc, int pageNo, int pageSize) {
        return pageNo <= 1 ? popularLoans(from, to, kdc, pageSize) : List.of();
    }

    @Override
    public List<LibraryBook> recommendations(List<String> isbn13s, RecommendType type) {
        return List.of();
    }

    @Override
    public Optional<LibraryDetail> detail(String isbn13) {
        return Optional.empty();
    }

    @Override
    public List<LibraryKeyword> keywords(String isbn13) {
        return List.of();
    }
}
