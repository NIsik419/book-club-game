package com.bookclub.game.genre;

import com.bookclub.game.book.client.BookApiException;
import com.bookclub.game.book.client.BookInfo;
import com.bookclub.game.book.library.LibraryClient;
import com.bookclub.game.book.library.LibraryClient.LibraryDetail;
import com.bookclub.game.book.library.LibraryClient.LibraryKeyword;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * 책 한 권의 게임 장르 결정. 카카오는 카테고리를 안 줘서 단계별로 보완한다.
 * <ol>
 *   <li>카테고리 문자열이 있으면(스텁) 기존 접두사 매핑({@link GenreMapper})</li>
 *   <li>없으면 정보나루 상세(KDC 분류 + 책소개) + 키워드로 판별 — 등록할 때(full)만, 네트워크 호출</li>
 *   <li>그래도 모르면 제목·카카오 소개글 키워드만으로 짐작 (검색 목록 표시용, 호출 없음)</li>
 * </ol>
 * KDC 가 시·수필·경제경영·역사예술·과학을 정하고, 소설(문학)일 때만 키워드로 추리·SF·만화 등으로 세분화한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookGenreResolver {

    private final GenreMapper genreMapper;
    private final GenreRepository genreRepository;
    private final LibraryClient libraryClient;

    /** 검색 목록용. 네트워크 호출 없이 카테고리/키워드만 */
    public Optional<Genre> resolveCheap(BookInfo book) {
        return resolve(book, false);
    }

    /** 등록용. 정보나루가 켜져 있으면 KDC·책소개·키워드까지 씀 */
    public Optional<Genre> resolveFull(BookInfo book) {
        return resolve(book, true);
    }

    private Optional<Genre> resolve(BookInfo book, boolean full) {
        Optional<Genre> byCategory = genreMapper.map(book.categoryName());
        if (byCategory.isPresent()) return byCategory;

        String kdcGenre = null;
        String extraText = "";
        if (full) {
            try {
                Optional<LibraryDetail> detail = libraryClient.detail(book.isbn13());
                if (detail.isPresent()) {
                    kdcGenre = KdcGenreMapper.map(detail.get().kdcNo()).orElse(null);
                    extraText = nullToEmpty(detail.get().description());
                }
                if (kdcGenre == null || "LITERATURE".equals(kdcGenre)) { // 소설이거나 분류 불명이면 키워드로 세분화
                    extraText += " " + keywordText(libraryClient.keywords(book.isbn13()));
                }
            } catch (BookApiException e) {
                log.warn("정보나루 장르 보완 실패, 키워드만 사용: {}", e.getMessage()); // 메시지에 키·URL 없음
            }
        }

        Optional<String> byKeyword = KeywordGenreClassifier.classify(book.title(), book.description(), extraText);
        String code;
        if (kdcGenre != null && !"LITERATURE".equals(kdcGenre)) {
            code = kdcGenre; // 시·수필·경제경영·역사예술·과학은 KDC 가 확실
        } else if (kdcGenre != null) {
            // 소설: 키워드가 추리/SF/만화를 가리킬 때만 세분화, 아니면 문학
            code = byKeyword.filter(k -> List.of("MYSTERY", "SF_FANTASY", "SUBCULTURE").contains(k)).orElse("LITERATURE");
        } else {
            code = byKeyword.orElse(null);
        }
        return code == null ? Optional.empty() : genreRepository.findById(code);
    }

    private static String keywordText(List<LibraryKeyword> keywords) {
        StringBuilder sb = new StringBuilder();
        for (LibraryKeyword k : keywords) {
            // 가중치가 높은 키워드일수록 여러 번 세어지게 (최대 3번)
            int times = k.weight() >= 2 ? 3 : k.weight() >= 1 ? 2 : 1;
            for (int i = 0; i < times; i++) sb.append(k.word()).append(' ');
        }
        return sb.toString();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
