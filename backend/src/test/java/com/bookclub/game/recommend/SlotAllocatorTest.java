package com.bookclub.game.recommend;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SlotAllocatorTest {

    private static Map<String, Integer> scores(int... s) {
        String[] g = {"LITERATURE", "MYSTERY", "SF_FANTASY", "ESSAY_POETRY", "HUMANITIES_SCIENCE", "HISTORY_ART",
                "SUBCULTURE", "BUSINESS_SELFHELP"};
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < g.length; i++) m.put(g[i], s[i]);
        return m;
    }

    @Test
    void 합이_항상_칸_수와_같다() {
        for (int slots = 1; slots <= 8; slots++) {
            Map<String, Integer> r = SlotAllocator.allocate(scores(30, 5, 0, 0, 12, 0, 0, 3), slots);
            assertThat(r.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(slots);
        }
    }

    @Test
    void 점수_높은_장르가_칸을_더_받지만_상한이_있다() {
        Map<String, Integer> r = SlotAllocator.allocate(scores(200, 0, 0, 0, 0, 0, 0, 0), 8);
        assertThat(r.get("LITERATURE")).isEqualTo(SlotAllocator.DEFAULT_MAX_PER_GENRE);
        assertThat(r.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(8);
        assertThat(r.keySet().iterator().next()).isEqualTo("LITERATURE");
    }

    @Test
    void 처음_하는_유저는_여러_장르에_고르게() {
        Map<String, Integer> r = SlotAllocator.allocate(scores(0, 0, 0, 0, 0, 0, 0, 0), 8);
        assertThat(r).hasSize(8).allSatisfy((g, n) -> assertThat(n).isEqualTo(1));
    }

    @Test
    void 취향_두_장르면_그쪽이_대부분() {
        Map<String, Integer> r = SlotAllocator.allocate(scores(0, 60, 0, 0, 0, 0, 40, 0), 7);
        assertThat(r.get("MYSTERY") + r.get("SUBCULTURE")).isGreaterThanOrEqualTo(5);
        assertThat(r.get("MYSTERY")).isGreaterThanOrEqualTo(r.get("SUBCULTURE"));
    }
}
