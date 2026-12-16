package com.bookclub.game.heroine;

import com.bookclub.game.book.Book;
import com.bookclub.game.common.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 책 이야기(독후감·읽는 중 기록)를 받는 부원: 그 책 장르 담당. 아직 잠겼거나 장르가 없으면 부장 서하 */
@Component
@RequiredArgsConstructor
public class BookReceiverPicker {

    public static final String DEFAULT_HEROINE = "seoha";

    private final HeroineRepository heroineRepository;
    private final UserHeroineRepository userHeroineRepository;

    public UserHeroine pick(Long userId, Book book) {
        String code = DEFAULT_HEROINE;
        if (book.getGenre() != null) {
            code = heroineRepository.findAllByOrderBySortOrderAsc().stream()
                    .filter(h -> h.getGenre().getCode().equals(book.getGenre().getCode()))
                    .map(Heroine::getCode).findFirst().orElse(DEFAULT_HEROINE);
        }
        UserHeroine uh = userHeroineRepository.findByUserIdAndHeroineCode(userId, code).orElse(null);
        if (uh == null || !uh.isUnlocked()) {
            uh = userHeroineRepository.findByUserIdAndHeroineCode(userId, DEFAULT_HEROINE)
                    .orElseThrow(() -> ApiException.notFound("HEROINE_NOT_FOUND", "그런 부원은 없어요."));
        }
        return uh;
    }
}
