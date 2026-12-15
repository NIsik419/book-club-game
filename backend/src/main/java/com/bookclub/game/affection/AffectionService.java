package com.bookclub.game.affection;

import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 호감도를 바꾸는 유일한 입구. 기록(affection_event)을 남기고 하루 상한을 적용 */
@Service
@RequiredArgsConstructor
public class AffectionService {

    private final AffectionEventRepository eventRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final AffectionPolicy policy;

    /** 독후감 선택 결과 반영. 실제로 올라간 값(상한 적용 후)을 돌려줌 */
    @Transactional
    public int grantReflection(UserHeroine uh, int rawDelta, Long reflectionId) {
        String code = uh.getHeroine().getCode();
        int today = eventRepository.sumSince(uh.getUser().getId(), code, AffectionSource.REFLECTION, startOfToday());
        int granted = policy.applyDailyCap(rawDelta, today);
        uh.addAffection(granted);
        userHeroineRepository.save(uh);
        eventRepository.save(new AffectionEvent(uh.getUser().getId(), code, AffectionSource.REFLECTION, granted, reflectionId));
        return granted;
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
        uh.addAffection(1);
        eventRepository.save(new AffectionEvent(userId, code, AffectionSource.CHAT, 1, null));
        return 1;
    }

    private static LocalDateTime startOfToday() {
        return LocalDate.now().atStartOfDay();
    }
}
