package com.bookclub.game.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 점수/해금 규칙. application.yml 의 game.* 로 조절.
 *
 * @param pointsPerBook   책 한 권 등록 시 기본 장르 점수
 * @param reviewBonus     한 줄 리뷰를 쓰면 추가 점수
 * @param unlockThreshold 히로인 해금에 필요한 장르 점수 (기본 30 = 책 2권)
 * @param nearUnlockRatio 이 비율 이상이면 로비 책장이 반짝임
 */
@ConfigurationProperties(prefix = "game")
public record GameProperties(int pointsPerBook, int reviewBonus, int unlockThreshold, double nearUnlockRatio) {
}
