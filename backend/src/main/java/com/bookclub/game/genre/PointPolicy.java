package com.bookclub.game.genre;

import com.bookclub.game.config.GameProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 책 1권 등록에 몇 점 줄지, 해금 문턱이 얼마인지. 순수 계산만 함 */
@Component
@RequiredArgsConstructor
public class PointPolicy {

    private final GameProperties properties;

    public int pointsForBook(String review) {
        int points = properties.pointsPerBook();
        if (review != null && !review.isBlank()) {
            points += properties.reviewBonus();
        }
        return points;
    }

    public int unlockThreshold() {
        return properties.unlockThreshold();
    }

    public boolean isUnlockable(int score) {
        return score >= properties.unlockThreshold();
    }

    /** 0.0 ~ 1.0 */
    public double progress(int score) {
        return Math.min(1.0, (double) score / properties.unlockThreshold());
    }

    public boolean isNearUnlock(int score) {
        return !isUnlockable(score) && progress(score) >= properties.nearUnlockRatio();
    }
}
