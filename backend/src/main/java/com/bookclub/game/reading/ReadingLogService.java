package com.bookclub.game.reading;

import com.bookclub.game.affection.AffectionService;
import com.bookclub.game.affection.PacingPolicy;
import com.bookclub.game.book.Book;
import com.bookclub.game.book.UserBook;
import com.bookclub.game.book.UserBookRepository;
import com.bookclub.game.book.UserBookStatus;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.genre.GenrePointService;
import com.bookclub.game.genre.GenrePointService.PointAwardResult;
import com.bookclub.game.heroine.BookReceiverPicker;
import com.bookclub.game.heroine.HeroineDtos.UnlockedHeroineResponse;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.reading.ReadingLogDtos.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 읽는 중 기록 ("오늘 읽었어" + 한 줄 메모). 두꺼운 책을 오래 읽는 사람도 매일 조금씩 오르게.
 * 점수는 하루 1번(책 상관없이): 호감도 +1(메모 5자 이상이면 +2), 장르 +1(책 한 권당 최대 +10).
 * 숫자는 {@link PacingPolicy}.
 */
@Service
@RequiredArgsConstructor
public class ReadingLogService {

    private final ReadingLogRepository logRepository;
    private final UserBookRepository userBookRepository;
    private final BookReceiverPicker receiverPicker;
    private final AffectionService affectionService;
    private final GenrePointService genrePointService;

    @Transactional
    public ReadingLogResponse log(Long userId, Long userBookId, String rawMemo) {
        UserBook userBook = userBookRepository.findByIdAndUserId(userBookId, userId)
                .orElseThrow(() -> ApiException.notFound("USER_BOOK_NOT_FOUND", "서재에 없는 책이에요."));
        if (userBook.getStatus() == UserBookStatus.READ) {
            throw ApiException.badRequest("BOOK_ALREADY_READ", "다 읽은 책이에요. 독후감을 써 봐요.");
        }
        LocalDate today = LocalDate.now();
        ReadingLog existing = logRepository.findByUserBookIdAndLogDate(userBookId, today).orElse(null);
        if (existing != null) {
            return new ReadingLogResponse(existing.getId(), true, false, logDays(userBookId), existing.getHeroineCode(),
                    0, 0, 0, null, null, 0, 0, List.of());
        }

        String memo = rawMemo == null || rawMemo.isBlank() ? null : rawMemo.strip();
        boolean rewarded = !logRepository.existsRewardedOn(userId, today);
        ReadingLog log = logRepository.save(new ReadingLog(userId, userBook, today, memo));
        if (!rewarded) {
            return new ReadingLogResponse(log.getId(), false, false, logDays(userBookId), null,
                    0, 0, 0, null, null, 0, 0, List.of());
        }

        Book book = userBook.getBook();
        UserHeroine receiver = receiverPicker.pick(userId, book);
        AffectionService.Result aff = affectionService.grantReadingLog(receiver, PacingPolicy.logAffection(memo), log.getId());

        int genrePoints = 0;
        PointAwardResult award = null;
        if (book.getGenre() != null) {
            genrePoints = PacingPolicy.logGenrePoints(logRepository.sumGenrePoints(userBookId));
            if (genrePoints > 0) {
                award = genrePointService.award(userBook.getUser(), book.getGenre(), genrePoints);
            }
        }
        log.reward(receiver.getHeroine().getCode(), aff.granted(), genrePoints);

        return new ReadingLogResponse(log.getId(), false, true, logDays(userBookId), receiver.getHeroine().getCode(),
                aff.granted(), aff.affectionAfter(), aff.bookmarks(), aff.gateOpensInDays(),
                book.getGenre() == null ? null : book.getGenre().getCode(), genrePoints,
                award == null ? 0 : award.scoreAfter(),
                award == null ? List.of() : award.unlockedHeroines().stream().map(UnlockedHeroineResponse::from).toList());
    }

    @Transactional(readOnly = true)
    public ReadingLogSummary summary(Long userId, Long userBookId) {
        userBookRepository.findByIdAndUserId(userBookId, userId)
                .orElseThrow(() -> ApiException.notFound("USER_BOOK_NOT_FOUND", "서재에 없는 책이에요."));
        List<ReadingLog> logs = logRepository.findAllByUserBookIdOrderByLogDateDesc(userBookId);
        LocalDate today = LocalDate.now();
        return new ReadingLogSummary(logs.size(), !logs.isEmpty() && logs.get(0).getLogDate().equals(today),
                logs.stream().limit(5).map(l -> new ReadingLogEntry(l.getLogDate(), l.getMemo())).toList());
    }

    private int logDays(Long userBookId) {
        return logRepository.findAllByUserBookIdOrderByLogDateDesc(userBookId).size();
    }
}
