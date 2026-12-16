package com.bookclub.game.affection;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 호감도·장르 점수가 오르는 속도 (순수 계산, DB 없음).
 * 책마다 두께도, 사람마다 읽는 속도도 달라서 "책 권수"만으로 점수를 주면 몰아 읽는 사람은 금방 끝나고
 * 두꺼운 책 읽는 사람은 지친다. 그래서 네 가지로 조절한다 (Jimin 12/16, 숫자는 tools/pacing-sim 시뮬레이션으로 정함).
 * <ol>
 *   <li>읽는 중 기록: "오늘 읽었어" 하루 1번 호감도 +1, 한 줄 메모까지 쓰면 +1 더. 장르 점수도 +1 (책 한 권당 최대 +10)</li>
 *   <li>주간 상한: 한 부원 호감도는 최근 7일 합 {@value #WEEKLY_CAP}까지. 넘친 건 버리지 않고 책갈피로 모은다</li>
 *   <li>큰 단계 날짜 조건: 독서 메이트(45)·특별한 사이(70)·둘도 없는 사이(100)는 그 부원 합류 후 3·6·9주가 지나야 열린다</li>
 *   <li>같은 날 두 번째 책부터 절반: 장르 점수와 독후감 호감도 모두</li>
 * </ol>
 * 결과: 2주에 1권 읽는 사람이 한 부원 100까지 약 64일, 주 2~3권 읽어도 64일(대신 책갈피가 많이 쌓임),
 * 한 달에 1권이면 약 4.5달. PacingSimulationTest 가 이 표를 다시 찍는다.
 */
public final class PacingPolicy {

    private PacingPolicy() {
    }

    /** 한 부원이 최근 7일(오늘 포함) 동안 받을 수 있는 호감도 합 */
    public static final int WEEKLY_CAP = 14;
    /** 같은 날 두 번째 책부터 곱하는 값 (올림, 최소 1) */
    public static final double SAME_DAY_FACTOR = 0.5;

    /** 읽는 중 기록 하루 1번의 호감도 */
    public static final int LOG_AFFECTION = 1;
    /** 메모까지 쓰면 더 주는 호감도 */
    public static final int LOG_MEMO_BONUS = 1;
    /** 이 글자 수 이상이어야 메모로 친다 */
    public static final int LOG_MEMO_MIN_LENGTH = 5;
    public static final int LOG_MEMO_MAX_LENGTH = 100;
    /** 읽는 중 기록 하루 1번의 장르 점수 */
    public static final int LOG_GENRE_POINTS = 1;
    /** 책 한 권에서 읽는 중 기록으로 받을 수 있는 장르 점수 합 */
    public static final int LOG_GENRE_CAP_PER_BOOK = 10;

    /** 단계 문턱 → 그 부원 합류 후 지나야 하는 날 수 */
    public static final Map<Integer, Integer> STAGE_GATE_DAYS;

    static {
        Map<Integer, Integer> m = new LinkedHashMap<>();
        m.put(AffectionStage.READING_MATE.threshold(), 21);
        m.put(AffectionStage.SPECIAL.threshold(), 42);
        m.put(AffectionStage.SOULMATE.threshold(), 63);
        STAGE_GATE_DAYS = Map.copyOf(m);
    }

    /** 오늘 nth 번째(0부터) 책/독후감이면 받는 값. 첫 번째는 그대로, 그 뒤는 절반(올림, 최소 1) */
    public static int sameDay(int amount, long nthToday) {
        if (amount <= 0 || nthToday <= 0) return amount;
        return Math.max(1, (int) Math.ceil(amount * SAME_DAY_FACTOR));
    }

    /** 읽는 중 기록 한 번의 호감도 */
    public static int logAffection(String memo) {
        boolean hasMemo = memo != null && memo.strip().length() >= LOG_MEMO_MIN_LENGTH;
        return LOG_AFFECTION + (hasMemo ? LOG_MEMO_BONUS : 0);
    }

    /** 읽는 중 기록 한 번의 장르 점수. 그 책에서 이미 받은 기록 점수가 상한이면 0 */
    public static int logGenrePoints(int alreadyFromThisBook) {
        return Math.max(0, Math.min(LOG_GENRE_POINTS, LOG_GENRE_CAP_PER_BOOK - alreadyFromThisBook));
    }

    /**
     * 날짜 조건 때문에 지금 올라갈 수 있는 최대 호감도. 합류 후 날짜가 안 찬 단계가 있으면 그 문턱 바로 아래.
     *
     * @param daysSinceJoin 그 부원이 합류한 날부터 지난 날 수 (같은 날이면 0). 모르면 null → 조건 없음
     */
    public static int gateMax(int affection, Long daysSinceJoin) {
        if (daysSinceJoin == null) return Integer.MAX_VALUE;
        int max = Integer.MAX_VALUE;
        for (Map.Entry<Integer, Integer> e : STAGE_GATE_DAYS.entrySet()) {
            int threshold = e.getKey();
            if (affection < threshold && daysSinceJoin < e.getValue()) {
                max = Math.min(max, threshold - 1);
            }
        }
        return max;
    }

    /** 지금 날짜 조건에 걸려 있는 다음 단계가 열리기까지 남은 날. 안 걸려 있으면 null */
    public static Integer daysUntilGateOpens(int affection, Long daysSinceJoin) {
        if (daysSinceJoin == null) return null;
        AffectionStage next = AffectionStage.of(affection).next();
        if (next == null) return null;
        Integer gate = STAGE_GATE_DAYS.get(next.threshold());
        if (gate == null || daysSinceJoin >= gate) return null;
        return (int) (gate - daysSinceJoin);
    }

    /**
     * 실제로 줄 호감도와 넘친 양.
     *
     * @param amount          상한 적용 전 값
     * @param affection       지금 호감도
     * @param grantedLast7    최근 7일(오늘 포함) 이 부원에게 이미 준 호감도 합
     * @param daysSinceJoin   합류 후 지난 날 (null 이면 날짜 조건 없음)
     */
    public static Split split(int amount, int affection, int grantedLast7, Long daysSinceJoin) {
        if (amount <= 0) return new Split(0, 0);
        int weeklyRoom = Math.max(0, WEEKLY_CAP - grantedLast7);
        int gateRoom = gateMax(affection, daysSinceJoin) == Integer.MAX_VALUE ? Integer.MAX_VALUE
                : Math.max(0, gateMax(affection, daysSinceJoin) - affection);
        int granted = Math.min(amount, Math.min(weeklyRoom, gateRoom));
        return new Split(granted, amount - granted);
    }

    /** granted: 호감도로 들어간 양, overflow: 책갈피로 돌린 양 */
    public record Split(int granted, int overflow) {
    }
}
