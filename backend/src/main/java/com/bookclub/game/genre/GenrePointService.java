package com.bookclub.game.genre;

import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import com.bookclub.game.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 장르 점수 적립 + 문턱 넘으면 그 장르 히로인 해금.
 * 게임 규칙의 핵심이라 단위 테스트 있음 (GenrePointServiceTest).
 */
@Service
@RequiredArgsConstructor
public class GenrePointService {

    private final UserGenreScoreRepository scoreRepository;
    private final UserHeroineRepository userHeroineRepository;
    private final PointPolicy pointPolicy;

    @Transactional
    public PointAwardResult award(User user, Genre genre, int points) {
        UserGenreScore score = scoreRepository.findByUserIdAndGenreCode(user.getId(), genre.getCode())
                .orElseGet(() -> scoreRepository.save(new UserGenreScore(user, genre)));

        int before = score.getScore();
        score.add(points);
        int after = score.getScore();

        List<Heroine> unlocked = List.of();
        if (pointPolicy.isUnlockable(after)) {
            unlocked = userHeroineRepository.findLockedByUserAndGenre(user.getId(), genre.getCode()).stream()
                    .peek(UserHeroine::unlock)
                    .map(UserHeroine::getHeroine)
                    .toList();
        }
        return new PointAwardResult(genre.getCode(), genre.getName(), points, before, after,
                pointPolicy.unlockThreshold(), unlocked);
    }

    public record PointAwardResult(
            String genreCode,
            String genreName,
            int pointsAdded,
            int scoreBefore,
            int scoreAfter,
            int threshold,
            List<Heroine> unlockedHeroines
    ) {
    }
}
