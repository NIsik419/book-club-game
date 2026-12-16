package com.bookclub.game.reflection;

import com.bookclub.game.card.CardDtos.CardView;
import com.bookclub.game.chat.llm.ReflectionReply;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

public final class ReflectionDtos {

    private ReflectionDtos() {
    }

    public record WriteRequest(@NotBlank String text) {
    }

    public record ChooseRequest(int choiceId) {
    }

    /** 선택지는 id 와 문장만. 말투 태그·반응·점수는 서버에만 있음 */
    public record ChoiceView(int id, String text) {
    }

    public record ReflectionResponse(Long reflectionId, String heroineCode, boolean skipped,
                                     List<ReflectionReply.Line> lines, List<ChoiceView> choices) {
    }

    /** stage 0~5. 단계를 넘었으면 stageUp=true, 새로 받은 카드는 newCards (보통 0~1장) */
    /**
     * bookmarksEarned: 주간 상한·날짜 조건으로 호감도 대신 책갈피로 간 양.
     * gateOpensInDays: 다음 단계가 합류 날짜 조건에 걸려 있으면 열리기까지 남은 날 (아니면 null)
     */
    public record ChooseResponse(ReflectionReply.Line reaction, int affectionDelta, int affectionAfter,
                                 boolean stageUp, int stage, String stageName, Integer nextThreshold,
                                 List<CardView> newCards, int bookmarksEarned, Integer gateOpensInDays) {
    }

    /** 서재 상세에서 다시 보기 */
    public record ReflectionDetailResponse(Long reflectionId, String heroineCode, boolean skipped, String text, String status,
                                           List<ReflectionReply.Line> lines, List<ChoiceView> choices,
                                           Integer chosenChoiceId, ReflectionReply.Line reaction,
                                           Integer affectionDelta) {
    }
}
