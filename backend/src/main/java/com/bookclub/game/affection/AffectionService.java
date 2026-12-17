package com.bookclub.game.affection;

import com.bookclub.game.card.CardDefinition;
import com.bookclub.game.card.CardService;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import com.bookclub.game.shop.BookmarkLog;
import com.bookclub.game.shop.BookmarkLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 호감도를 바꾸는 유일한 입구. 기록(affection_event)을 남기고 상한을 적용, 단계를 넘으면 카드 지급.
 * 속도 규칙(주간 상한·단계 날짜 조건·같은 날 절반)은 {@link PacingPolicy}.
 */
@Service
@RequiredArgsConstructor
public class AffectionService {

    private final AffectionEventRepository eventRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final AffectionPolicy policy;
    private final CardService cardService;
    private final com.bookclub.game.user.UserRepository userRepository;
    private final BookmarkLogRepository bookmarkLogRepository;

    /**
     * 호감도 반영 결과: 실제로 올라간 값, 단계 변화, 새로 받은 카드,
     * 책갈피로 돌린 양, 날짜 조건에 걸렸으면 다음 단계가 열리기까지 남은 날
     */
    public record Result(int granted, int affectionAfter, AffectionStage stageBefore, AffectionStage stageAfter,
                         List<CardDefinition> newCards, int bookmarks, Integer gateOpensInDays) {
        public boolean stageUp() {
            return stageAfter.number() > stageBefore.number();
        }
    }

    /** 독후감 선택 결과 반영: 같은 날 두 번째부터 절반 → 하루 상한 → 주간 상한·날짜 조건 */
    @Transactional
    public Result grantReflection(UserHeroine uh, int rawDelta, Long reflectionId) {
        String code = uh.getHeroine().getCode();
        Long userId = uh.getUser().getId();
        long nthToday = eventRepository.countByUserIdAndSourceAndCreatedAtGreaterThanEqual(
                userId, AffectionSource.REFLECTION, startOfToday());
        int halved = PacingPolicy.sameDay(rawDelta, nthToday);
        int today = eventRepository.sumSince(userId, code, AffectionSource.REFLECTION, startOfToday());
        int daily = policy.applyDailyCap(halved, today);
        return settle(uh, daily, AffectionSource.REFLECTION, reflectionId);
    }

    /** 읽는 중 기록 한 번 */
    @Transactional
    public Result grantReadingLog(UserHeroine uh, int amount, Long logId) {
        return settle(uh, amount, AffectionSource.LOG, logId);
    }

    /** 채팅은 하루 첫 대화에만 +1 (주간 상한 안에서) */
    @Transactional
    public int grantDailyChat(UserHeroine uh) {
        String code = uh.getHeroine().getCode();
        Long userId = uh.getUser().getId();
        if (eventRepository.existsByUserIdAndHeroineCodeAndSourceAndCreatedAtGreaterThanEqual(
                userId, code, AffectionSource.CHAT, startOfToday())) {
            return 0;
        }
        return settle(uh, 1, AffectionSource.CHAT, null).granted();
    }

    /** 주간 상한·날짜 조건을 적용해 호감도에 넣고, 넘친 건 책갈피로 */
    private Result settle(UserHeroine uh, int amount, AffectionSource source, Long refId) {
        String code = uh.getHeroine().getCode();
        Long userId = uh.getUser().getId();
        int last7 = eventRepository.sumAllSince(userId, code, LocalDate.now().minusDays(6).atStartOfDay());
        Long days = daysSinceJoin(uh);
        PacingPolicy.Split split = PacingPolicy.split(amount, uh.getAffection(), last7, days);

        AffectionStage before = AffectionStage.of(uh.getAffection());
        uh.addAffection(split.granted());
        if (split.overflow() > 0) {
            userRepository.findById(userId).ifPresent(u -> u.addBookmarks(split.overflow()));
            bookmarkLogRepository.save(new BookmarkLog(userId, split.overflow(), bookmarkGainReason(uh, source)));
        }
        userHeroineRepository.save(uh);
        AffectionStage after = AffectionStage.of(uh.getAffection());
        List<CardDefinition> cards = split.granted() > 0
                ? cardService.grantUpTo(userId, code, uh.getAffection()) : List.of();
        eventRepository.save(new AffectionEvent(userId, code, source, split.granted(), refId, split.overflow()));
        return new Result(split.granted(), uh.getAffection(), before, after, cards, split.overflow(),
                PacingPolicy.daysUntilGateOpens(uh.getAffection(), days));
    }

    /** 합류한 날부터 지난 날 수. 합류 시각을 모르면(옛 데이터) 날짜 조건 없음 */
    static Long daysSinceJoin(UserHeroine uh) {
        if (uh.getUnlockedAt() == null) return null;
        return ChronoUnit.DAYS.between(uh.getUnlockedAt().toLocalDate(), LocalDate.now());
    }

    private static String bookmarkGainReason(UserHeroine uh, AffectionSource source) {
        String name = uh.getHeroine().getName();
        String activity = switch (source) {
            case REFLECTION -> "독후감";
            case LOG -> "오늘 읽었어";
            case CHAT -> "대화";
            default -> "활동";
        };
        return name + " · " + activity + " 넘친 호감도";
    }

    private static LocalDateTime startOfToday() {
        return LocalDate.now().atStartOfDay();
    }
}
