package com.bookclub.game.heroine;

import java.util.List;

public final class HeroineDtos {

    private HeroineDtos() {
    }

    /** 부원 명부 / 부원 탭 한 칸. 잠긴 히로인은 이름 대신 실루엣 + 장르 힌트 */
    public record HeroineStateResponse(
            String code,
            String name,          // 잠겨 있으면 null
            String title,
            String genreCode,
            String genreName,
            String genreHint,
            boolean unlocked,
            boolean main,
            boolean firstMeetSeen,
            int affection,
            int stage,            // 호감도 단계 0~5
            String stageName,
            Integer nextStageAt,  // 다음 단계 호감도. 마지막 단계면 null
            int genreScore,
            int threshold,
            double progress,
            boolean nearUnlock,
            String greeting       // 잠겨 있으면 null
    ) {
    }

    public record HeroineDetailResponse(
            HeroineStateResponse state,
            String personality,
            List<String> firstMeetStory
    ) {
    }

    /** 해금 이벤트 연출용: 등록 결과 화면에서 바로 스토리 재생 */
    public record UnlockedHeroineResponse(String code, String name, String title, String genreName,
                                          List<String> firstMeetStory) {
        public static UnlockedHeroineResponse from(Heroine h) {
            return new UnlockedHeroineResponse(h.getCode(), h.getName(), h.getTitle(), h.getGenre().getName(),
                    h.storyLines());
        }
    }

    public record SetMainRequest(String code) {
    }
}
