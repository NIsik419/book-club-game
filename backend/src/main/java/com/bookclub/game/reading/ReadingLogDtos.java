package com.bookclub.game.reading;

import com.bookclub.game.heroine.HeroineDtos.UnlockedHeroineResponse;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public final class ReadingLogDtos {

    private ReadingLogDtos() {
    }

    /** memo 는 없어도 됨. 5자 이상이면 호감도 +1 더 */
    public record ReadingLogRequest(@Size(max = 100) String memo) {
    }

    /**
     * alreadyLoggedToday: 이 책은 오늘 이미 기록함 (아무것도 안 바뀜).
     * rewarded: 점수를 받았는지 (점수는 하루 1번, 다른 책에 먼저 기록했으면 false).
     */
    public record ReadingLogResponse(
            Long logId, boolean alreadyLoggedToday, boolean rewarded, int logDays,
            String heroineCode, int affectionDelta, int affectionAfter, int bookmarksEarned, Integer gateOpensInDays,
            String genreCode, int genrePointsAdded, int genreScoreAfter,
            List<UnlockedHeroineResponse> unlockedHeroines
    ) {
    }

    public record ReadingLogEntry(LocalDate day, String memo) {
    }

    public record ReadingLogSummary(int logDays, boolean loggedToday, List<ReadingLogEntry> recent) {
    }
}
