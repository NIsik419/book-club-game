package com.bookclub.game.genre;

import com.bookclub.game.config.GameProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PointPolicyTest {

    private final PointPolicy policy = new PointPolicy(new GameProperties(15, 5, 30, 0.8));

    @Test
    void 리뷰를_쓰면_보너스가_붙는다() {
        assertThat(policy.pointsForBook(null)).isEqualTo(15);
        assertThat(policy.pointsForBook("  ")).isEqualTo(15);
        assertThat(policy.pointsForBook("재밌었다")).isEqualTo(20);
    }

    @Test
    void 문턱_80퍼센트부터_해금_직전으로_본다() {
        assertThat(policy.isNearUnlock(23)).isFalse();
        assertThat(policy.isNearUnlock(24)).isTrue();
        assertThat(policy.isNearUnlock(30)).isFalse(); // 이미 해금 가능
        assertThat(policy.isUnlockable(30)).isTrue();
        assertThat(policy.progress(45)).isEqualTo(1.0);
    }
}
