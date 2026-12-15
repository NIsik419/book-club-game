package com.bookclub.game.book.library;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Random;

/**
 * 추천 열 번 중 두세 번(기본 25%)만 정보나루 "요즘 인기"(인기대출)에서 뽑고,
 * 나머지는 취향 점수 추천(마니아/다독자 추천 등 후보 풀)에 쓴다.
 */
@Component
public class PopularRecommendPolicy {

    private final double ratio;

    public PopularRecommendPolicy(@Value("${recommend.popular-ratio:0.25}") double ratio) {
        this.ratio = Math.max(0, Math.min(1, ratio));
    }

    public boolean usePopular(Random random) {
        return random.nextDouble() < ratio;
    }
}
