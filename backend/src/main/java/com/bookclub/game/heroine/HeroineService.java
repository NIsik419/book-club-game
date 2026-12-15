package com.bookclub.game.heroine;

import com.bookclub.game.affection.AffectionStage;
import com.bookclub.game.common.ApiException;
import com.bookclub.game.genre.PointPolicy;
import com.bookclub.game.genre.UserGenreScore;
import com.bookclub.game.genre.UserGenreScoreRepository;
import com.bookclub.game.heroine.HeroineDtos.HeroineDetailResponse;
import com.bookclub.game.heroine.HeroineDtos.HeroineStateResponse;
import com.bookclub.game.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HeroineService {

    private final HeroineRepository heroineRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final UserGenreScoreRepository scoreRepository;
    private final PointPolicy pointPolicy;

    /** 회원가입 직후: 모든 히로인 상태 행 생성, 기본 해금 히로인을 메인으로 */
    @Transactional
    public void initializeFor(User user) {
        boolean mainAssigned = false;
        for (Heroine heroine : heroineRepository.findAllByOrderBySortOrderAsc()) {
            UserHeroine uh = new UserHeroine(user, heroine);
            if (!mainAssigned && heroine.isUnlockedByDefault()) {
                uh.setMain(true);
                mainAssigned = true;
            }
            userHeroineRepository.save(uh);
        }
    }

    @Transactional(readOnly = true)
    public List<HeroineStateResponse> states(Long userId) {
        Map<String, Integer> scores = scoreMap(userId);
        return userHeroineRepository.findAllByUserId(userId).stream()
                .sorted(Comparator.comparingInt(uh -> uh.getHeroine().getSortOrder()))
                .map(uh -> toState(uh, scores))
                .toList();
    }

    @Transactional(readOnly = true)
    public HeroineDetailResponse detail(Long userId, String code) {
        UserHeroine uh = load(userId, code);
        HeroineStateResponse state = toState(uh, scoreMap(userId));
        if (!uh.isUnlocked()) {
            return new HeroineDetailResponse(state, null, List.of());
        }
        Heroine h = uh.getHeroine();
        return new HeroineDetailResponse(state, h.getPersonality(), h.storyLines());
    }

    @Transactional
    public void setMain(Long userId, String code) {
        UserHeroine target = load(userId, code);
        if (!target.isUnlocked()) {
            throw ApiException.badRequest("HEROINE_LOCKED", "아직 합류하지 않은 부원이에요.");
        }
        userHeroineRepository.findByUserIdAndMainTrue(userId).ifPresent(prev -> prev.setMain(false));
        target.setMain(true);
    }

    @Transactional
    public void markFirstMeetSeen(Long userId, String code) {
        load(userId, code).markFirstMeetSeen();
    }

    @Transactional(readOnly = true)
    public UserHeroine requireUnlocked(Long userId, String code) {
        UserHeroine uh = load(userId, code);
        if (!uh.isUnlocked()) {
            throw ApiException.badRequest("HEROINE_LOCKED", "아직 합류하지 않은 부원이에요.");
        }
        return uh;
    }

    private UserHeroine load(Long userId, String code) {
        return userHeroineRepository.findByUserIdAndHeroineCode(userId, code)
                .orElseThrow(() -> ApiException.notFound("HEROINE_NOT_FOUND", "그런 부원은 없어요."));
    }

    private Map<String, Integer> scoreMap(Long userId) {
        return scoreRepository.findAllByUserId(userId).stream()
                .collect(Collectors.toMap(s -> s.getGenre().getCode(), UserGenreScore::getScore));
    }

    private HeroineStateResponse toState(UserHeroine uh, Map<String, Integer> scores) {
        Heroine h = uh.getHeroine();
        int score = scores.getOrDefault(h.getGenre().getCode(), 0);
        boolean unlocked = uh.isUnlocked();
        AffectionStage stage = AffectionStage.of(uh.getAffection());
        AffectionStage next = stage.next();
        return new HeroineStateResponse(
                h.getCode(),
                unlocked ? h.getName() : null,
                h.getTitle(),
                h.getGenre().getCode(),
                h.getGenre().getName(),
                h.getGenre().getHint(),
                unlocked,
                uh.isMain(),
                uh.isFirstMeetSeen(),
                uh.getAffection(),
                stage.number(),
                stage.label(),
                next == null ? null : next.threshold(),
                score,
                pointPolicy.unlockThreshold(),
                unlocked ? 1.0 : pointPolicy.progress(score),
                !unlocked && pointPolicy.isNearUnlock(score),
                unlocked ? h.getGreeting() : null);
    }
}
