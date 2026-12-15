package com.bookclub.game.genre;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GenreMapperTest {

    private final Genre literature = new Genre("LITERATURE", "문학·고전", "", "소설", "#000000", 1);
    private final Genre mystery = new Genre("MYSTERY", "추리", "", "추리", "#000000", 2);
    private final List<GenreCategoryMapping> mappings = List.of(
            new GenreCategoryMapping("국내도서>소설/시/희곡", literature),
            new GenreCategoryMapping("국내도서>소설/시/희곡>추리/미스터리소설", mystery));

    @Test
    void 가장_긴_접두사가_이긴다() {
        assertThat(GenreMapper.bestMatch("국내도서>소설/시/희곡>추리/미스터리소설>일본 추리/미스터리소설", mappings))
                .contains(mystery);
        assertThat(GenreMapper.bestMatch("국내도서>소설/시/희곡>독일소설", mappings)).contains(literature);
    }

    @Test
    void 매핑이_없으면_빈값() {
        assertThat(GenreMapper.bestMatch("국내도서>요리/살림>집밥", mappings)).isEmpty();
        assertThat(GenreMapper.bestMatch(null, mappings)).isEmpty();
    }
}
