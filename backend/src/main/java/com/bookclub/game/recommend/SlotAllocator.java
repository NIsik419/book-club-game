package com.bookclub.game.recommend;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 취향 칸(7~8칸)을 장르 점수 비율로 장르에 나눠 줌.
 * 점수에 smoothing 을 더해서 처음 하는 유저도 여러 장르를 보고, 한 장르가 칸을 다 먹지 않게 상한을 둔다.
 * 나머지는 최대 잉여(largest remainder)로 나눠서 합이 정확히 slots 가 되게 한다.
 */
public final class SlotAllocator {

    public static final int DEFAULT_SMOOTHING = 5;
    public static final int DEFAULT_MAX_PER_GENRE = 4;

    private SlotAllocator() {
    }

    public static Map<String, Integer> allocate(Map<String, Integer> genreScores, int slots) {
        return allocate(genreScores, slots, DEFAULT_SMOOTHING, DEFAULT_MAX_PER_GENRE);
    }

    /**
     * @param genreScores 장르 코드 → 점수 (모든 장르를 넣을 것. 순서가 동점 순서가 됨)
     * @return 칸이 1개 이상인 장르만, 칸 많은 순
     */
    public static Map<String, Integer> allocate(Map<String, Integer> genreScores, int slots, int smoothing, int maxPerGenre) {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (genreScores.isEmpty() || slots <= 0) return result;
        int cap = Math.max(maxPerGenre, (int) Math.ceil((double) slots / genreScores.size()));

        List<String> genres = new ArrayList<>(genreScores.keySet());
        Map<String, Integer> given = new LinkedHashMap<>();
        genres.forEach(g -> given.put(g, 0));
        int left = slots;
        // 상한에 걸린 장르를 빼고 남은 칸을 다시 나누는 걸 반복
        while (left > 0) {
            List<String> open = genres.stream().filter(g -> given.get(g) < cap).toList();
            if (open.isEmpty()) break;
            double total = open.stream().mapToDouble(g -> weight(genreScores.get(g), smoothing)).sum();
            Map<String, Double> remainder = new LinkedHashMap<>();
            int handed = 0;
            for (String g : open) {
                double share = left * weight(genreScores.get(g), smoothing) / total;
                int whole = Math.min((int) Math.floor(share), cap - given.get(g));
                given.merge(g, whole, Integer::sum);
                handed += whole;
                remainder.put(g, share - Math.floor(share));
            }
            left -= handed;
            if (handed > 0) continue;
            // 정수 몫이 다 0이면 나머지 큰 장르부터 한 칸씩
            List<String> byRemainder = new ArrayList<>(remainder.keySet());
            byRemainder.sort(Comparator.comparingDouble((String g) -> remainder.get(g)).reversed()
                    .thenComparing(g -> -genreScores.get(g)));
            for (String g : byRemainder) {
                if (left == 0) break;
                if (given.get(g) >= cap) continue;
                given.merge(g, 1, Integer::sum);
                left--;
            }
        }
        genres.stream()
                .filter(g -> given.get(g) > 0)
                .sorted(Comparator.comparingInt((String g) -> given.get(g)).reversed()
                        .thenComparing(g -> -genreScores.get(g)))
                .forEach(g -> result.put(g, given.get(g)));
        return result;
    }

    private static double weight(Integer score, int smoothing) {
        return Math.max(0, score == null ? 0 : score) + smoothing;
    }
}
