package com.bookclub.game.recommend;

import com.bookclub.game.auth.AuthUser;
import com.bookclub.game.recommend.RecommendationDtos.RecommendationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recommendations")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    /** 추천 10권: 취향 점수 칸 7~8권 + "요즘 인기" 2~3권 */
    @GetMapping
    public RecommendationResponse recommendations(@AuthenticationPrincipal AuthUser authUser) {
        return recommendationService.recommend(authUser.id());
    }
}
