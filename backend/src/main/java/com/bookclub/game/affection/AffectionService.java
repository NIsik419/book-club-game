package com.bookclub.game.affection;

import com.bookclub.game.card.CardDefinition;
import com.bookclub.game.card.CardService;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** 호감도를 바꾸는 유일한 입구. 기록(affection_event)을 남기고 하루 상한을 적용, 단계를 넘으면 카드 지급 */
@Service
@RequiredArgsConstructor
public class AffectionService {

    private final AffectionEventRepository eventRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final AffectionPolicy policy;
    private final CardService cardService;

    /** 호감도 반영 결과: 실제로 올라간 값, 단계 변화, 새로 받은 카드 */
    public record Result(int granted, int affectionAfter, AffectionStage stageBefore, AffectionStage stageAfter,
                         List<CardDefinition> newCards) {
        public boolean stageUp() {
            return stageAfter.number() > stageBefore.number();
        }
    }

    /** 독후감 선택 결과 반영 (상한 적용 후 값 + 단계·카드) */
    @Transactional
    public Result grantReflection(UserHeroine uh, int rawDelta, Long reflectionId) {
        String code = uh.getHeroine().getCode();
        int today = eventRepository.sumSince(uh.getUser().getId(), code, AffectionSource.REFLECTION, startOfToday());
        int granted = policy.applyDailyCap(rawDelta, today);
        Result result = apply(uh, granted);
        eventRepository.save(new AffectionEvent(uh.getUser().getId(), code, AffectionSource.REFLECTION, granted, reflectionId));
        return result;
    }

    /** 채팅은 하루 첫 대화에만 +1 */
    @Transactional
    public int grantDailyChat(UserHeroine uh) {
        String code = uh.getHeroine().getCode();
        Long userId = uh.getUser().getId();
        if (eventRepository.existsByUserIdAndHeroineCodeAndSourceAndCreatedAtGreaterThanEqual(
                userId, code, AffectionSource.CHAT, startOfToday())) {
            return 0;
        }
        apply(uh, 1);
        eventRepository.save(new AffectionEvent(userId, code, AffectionSource.CHAT, 1, null));
        return 1;
    }

    private Result apply(UserHeroine uh, int amount) {
        AffectionStage before = AffectionStage.of(uh.getAffection());
        uh.addAffection(amount);
        userHeroineRepository.save(uh);
        AffectionStage after = AffectionStage.of(uh.getAffection());
        List<CardDefinition> cards = cardService.grantUpTo(uh.getUser().getId(), uh.getHeroine().getCode(), uh.getAffection());
        return new Result(amount, uh.getAffection(), before, after, cards);
    }

    private static LocalDateTime startOfToday() {
        return LocalDate.now().atStartOfDay();
    }
}
