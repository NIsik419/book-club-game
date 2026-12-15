package com.bookclub.game.genre;

import com.bookclub.game.config.GameProperties;
import com.bookclub.game.genre.GenrePointService.PointAwardResult;
import com.bookclub.game.heroine.Heroine;
import com.bookclub.game.heroine.UserHeroine;
import com.bookclub.game.heroine.UserHeroineRepository;
import com.bookclub.game.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GenrePointServiceTest {

    private final UserGenreScoreRepository scoreRepository = mock(UserGenreScoreRepository.class);
    private final UserHeroineRepository userHeroineRepository = mock(UserHeroineRepository.class);
    private final PointPolicy policy = new PointPolicy(new GameProperties(15, 0, 30, 0.8));
    private final GenrePointService service = new GenrePointService(scoreRepository, userHeroineRepository, policy);

    private User user;
    private Genre mystery;
    private UserHeroine chaerin;
    private UserGenreScore score;

    @BeforeEach
    void setUp() {
        user = new User("me@test.com", "hash", "신입");
        ReflectionTestUtils.setField(user, "id", 1L);
        mystery = new Genre("MYSTERY", "추리", "", "추리", "#000000", 2);
        Heroine heroine = new Heroine("chaerin", "한채린", null, mystery, "", "", "채린|안녕", false, 2);
        chaerin = new UserHeroine(user, heroine);
        score = new UserGenreScore(user, mystery);

        when(scoreRepository.findByUserIdAndGenreCode(1L, "MYSTERY")).thenReturn(Optional.of(score));
        when(userHeroineRepository.findLockedByUserAndGenre(1L, "MYSTERY"))
                .thenAnswer(inv -> chaerin.isUnlocked() ? List.of() : List.of(chaerin));
    }

    @Test
    void 한_권이면_점수만_오르고_해금은_안된다() {
        PointAwardResult result = service.award(user, mystery, 15);

        assertThat(result.scoreBefore()).isZero();
        assertThat(result.scoreAfter()).isEqualTo(15);
        assertThat(result.unlockedHeroines()).isEmpty();
        assertThat(chaerin.isUnlocked()).isFalse();
        verify(userHeroineRepository, never()).findLockedByUserAndGenre(any(), any());
    }

    @Test
    void 두_권째에_문턱을_넘으면_해금된다() {
        service.award(user, mystery, 15);
        PointAwardResult result = service.award(user, mystery, 15);

        assertThat(result.scoreAfter()).isEqualTo(30);
        assertThat(result.unlockedHeroines()).extracting(Heroine::getCode).containsExactly("chaerin");
        assertThat(chaerin.isUnlocked()).isTrue();
        assertThat(chaerin.getUnlockedAt()).isNotNull();
    }

    @Test
    void 이미_해금된_뒤엔_다시_해금_이벤트가_나오지_않는다() {
        service.award(user, mystery, 30);
        PointAwardResult again = service.award(user, mystery, 15);

        assertThat(again.scoreAfter()).isEqualTo(45);
        assertThat(again.unlockedHeroines()).isEmpty();
    }

    @Test
    void 점수_행이_없으면_새로_만든다() {
        when(scoreRepository.findByUserIdAndGenreCode(1L, "MYSTERY")).thenReturn(Optional.empty());
        when(scoreRepository.save(any(UserGenreScore.class))).thenAnswer(inv -> inv.getArgument(0));

        PointAwardResult result = service.award(user, mystery, 15);

        assertThat(result.scoreAfter()).isEqualTo(15);
        verify(scoreRepository).save(any(UserGenreScore.class));
    }
}
