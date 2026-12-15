package com.bookclub.game.genre;

import com.bookclub.game.auth.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/genres")
@RequiredArgsConstructor
public class GenreController {

    private final GenreRepository genreRepository;
    private final UserGenreScoreRepository scoreRepository;
    private final PointPolicy pointPolicy;

    /** 책장 책 오른쪽 페이지의 장르 점수 막대 */
    @GetMapping("/scores")
    @Transactional(readOnly = true)
    public List<GenreScoreResponse> scores(@AuthenticationPrincipal AuthUser authUser) {
        Map<String, Integer> scores = scoreRepository.findAllByUserId(authUser.id()).stream()
                .collect(Collectors.toMap(s -> s.getGenre().getCode(), UserGenreScore::getScore));
        return genreRepository.findAllByOrderBySortOrderAsc().stream()
                .map(g -> {
                    int score = scores.getOrDefault(g.getCode(), 0);
                    return new GenreScoreResponse(g.getCode(), g.getName(), g.getColor(), score,
                            pointPolicy.unlockThreshold(), pointPolicy.progress(score), pointPolicy.isNearUnlock(score));
                })
                .toList();
    }
}
