package com.bookclub.game.affection;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 독자 유형별로 실제 규칙(PacingPolicy + AffectionPolicy 하루 상한)을 400일 돌려서
 * 단계마다 며칠 걸리는지 표를 찍고, 목표를 지키는지 본다. 탐색용 원본은 tools/pacing-sim/sim.py.
 * 가정: 모든 책이 같은 장르(그 부원)로 가는 가장 빠른 경우, 부원은 첫날 합류.
 */
class PacingSimulationTest {

    static final int[] STAGES = {10, 25, 45, 70, 100};
    static final int HORIZON = 400;
    static final int POINTS_PER_BOOK = 15;
    static final int UNLOCK_THRESHOLD = 30;

    /** finish: 그날 다 읽은 권수, log: 기록하는 날, chat: 그 부원과 채팅하는 날, raw: 독후감 한 번 원래 점수, memoRate: 기록에 메모 쓰는 비율 */
    record Reader(String name, Map<Integer, Integer> finish, IntPredicate log, IntPredicate chat, int raw, double memoRate) {
    }

    static List<Reader> readers() {
        List<Reader> r = new ArrayList<>();
        r.add(new Reader("light 한 달 1권", every(30, 29), d -> d % 7 == 1 || d % 7 == 4, d -> d % 7 == 3, 5, 0.5));
        r.add(new Reader("normal 2주 1권", every(14, 13), d -> Set.of(0, 2, 4, 5).contains(d % 7),
                d -> Set.of(1, 3, 6).contains(d % 7), 5, 0.5));
        Map<Integer, Integer> heavy = new HashMap<>();
        for (int d = 0; d < HORIZON; d++) if (d % 7 == 2 || d % 7 == 6 || d % 14 == 4) heavy.put(d, 1);
        r.add(new Reader("heavy 주 2~3권", heavy, d -> true, d -> d % 7 != 0 && d % 7 != 3, 6, 1.0));
        r.add(new Reader("binge 첫날 5권", Map.of(0, 5), d -> false, d -> false, 6, 0));
        r.add(new Reader("thick 두꺼운 책", every(30, 29), d -> true, d -> Set.of(1, 3, 6).contains(d % 7), 5, 0.7));
        return r;
    }

    static Map<Integer, Integer> every(int period, int offset) {
        Map<Integer, Integer> m = new HashMap<>();
        for (int d = 0; d < HORIZON; d++) if (d % period == offset) m.put(d, 1);
        return m;
    }

    /** 단계 문턱 → 도달한 날(1일째부터). 못 가면 없음. 끝에 "overflow" 키로 넘친 양 */
    static Map<Integer, Integer> simulateAffection(Reader reader) {
        AffectionPolicy policy = new AffectionPolicy();
        int affection = 0, overflow = 0;
        double memoAcc = 0;
        int[] granted = new int[HORIZON];
        Map<Integer, Integer> reach = new LinkedHashMap<>();
        for (int d = 0; d < HORIZON; d++) {
            List<Integer> gains = new ArrayList<>();
            int reflToday = 0;
            for (int i = 0; i < reader.finish().getOrDefault(d, 0); i++) {
                int g = policy.applyDailyCap(PacingPolicy.sameDay(reader.raw(), i), reflToday);
                reflToday += g;
                gains.add(g);
            }
            if (reader.log().test(d)) {
                memoAcc += reader.memoRate();
                boolean memo = memoAcc >= 1;
                if (memo) memoAcc -= 1;
                gains.add(PacingPolicy.logAffection(memo ? "한 줄 메모를 씀" : null));
            }
            if (reader.chat().test(d)) gains.add(1);
            for (int g : gains) {
                int last7 = 0;
                for (int k = Math.max(0, d - 6); k <= d; k++) last7 += granted[k];
                PacingPolicy.Split s = PacingPolicy.split(g, affection, last7, (long) d);
                affection += s.granted();
                granted[d] += s.granted();
                overflow += s.overflow();
            }
            for (int th : STAGES) if (affection >= th) reach.putIfAbsent(th, d + 1);
        }
        reach.put(-1, overflow);
        return reach;
    }

    /** 한 장르만 읽을 때 그 장르 부원이 합류하는 날 */
    static Integer genreUnlockDay(Reader reader) {
        int score = 0, fromThisBook = 0;
        for (int d = 0; d < HORIZON; d++) {
            if (reader.log().test(d)) {
                int p = PacingPolicy.logGenrePoints(fromThisBook);
                score += p;
                fromThisBook += p;
            }
            for (int i = 0; i < reader.finish().getOrDefault(d, 0); i++) {
                score += PacingPolicy.sameDay(POINTS_PER_BOOK, i);
                fromThisBook = 0;
            }
            if (score >= UNLOCK_THRESHOLD) return d + 1;
        }
        return null;
    }

    @Test
    void 독자_유형별_단계_도달일_표() {
        Map<String, Map<Integer, Integer>> table = new LinkedHashMap<>();
        StringBuilder sb = new StringBuilder("\n유형              10    25    45    70   100  책갈피  부원합류\n");
        for (Reader r : readers()) {
            Map<Integer, Integer> reach = simulateAffection(r);
            table.put(r.name().split(" ")[0], reach);
            sb.append(String.format("%-16s", r.name()));
            for (int th : STAGES) sb.append(String.format("%6s", reach.containsKey(th) ? reach.get(th) : "-"));
            sb.append(String.format("%8d%8s%n", reach.get(-1), r.name().startsWith("binge") ? "-" : genreUnlockDay(r)));
        }
        System.out.println(sb);

        // 2주에 1권: 한 부원 100까지 두세 달
        assertThat(table.get("normal").get(100)).isBetween(60, 90);
        // 보통 독자는 주간 상한에 거의 안 걸림
        assertThat(table.get("normal").get(-1)).isLessThan(20);
        // 많이 읽어도 8주보다 빠르지 않음
        assertThat(table.get("heavy").get(100)).isGreaterThanOrEqualTo(56);
        // 몰아 읽어도 하루에 책 친구(25)까지 못 감
        assertThat(table.get("binge")).doesNotContainKey(25);
        // 한 달에 1권도 책 친구까지 한 달 남짓, 독서 메이트까지 석 달 안
        assertThat(table.get("light").get(25)).isLessThanOrEqualTo(45);
        assertThat(table.get("light").get(45)).isLessThanOrEqualTo(90);
        // 두꺼운 책 + 매일 기록이면 보통 독자와 비슷
        assertThat(table.get("thick").get(100)).isLessThanOrEqualTo(110);
    }

    @Test
    void 몰아서_5권_등록해도_하루에_부원은_한_명까지_합류() {
        int a = 0, b = 0;
        for (int i = 0; i < 5; i++) {
            int p = PacingPolicy.sameDay(POINTS_PER_BOOK, i);
            if (i % 2 == 0) a += p; else b += p; // 두 장르 번갈아
        }
        Set<Integer> unlocked = new HashSet<>();
        if (a >= UNLOCK_THRESHOLD) unlocked.add(1);
        if (b >= UNLOCK_THRESHOLD) unlocked.add(2);
        assertThat(unlocked).hasSize(1);
    }

    @Test
    void 두꺼운_책도_기록하면_부원이_더_빨리_합류() {
        Reader thick = readers().get(4);
        Reader light = readers().get(0);
        assertThat(genreUnlockDay(thick)).isLessThan(genreUnlockDay(light));
        assertThat(genreUnlockDay(readers().get(1))).isLessThanOrEqualTo(28); // 2주 1권이면 4주 안
    }
}
