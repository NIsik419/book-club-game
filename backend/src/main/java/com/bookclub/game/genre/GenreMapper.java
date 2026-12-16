package com.bookclub.game.genre;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 알라딘 categoryName → 게임 장르. 가장 긴 접두사 매칭.
 * 매핑이 없으면 Optional.empty() (점수 없이 책만 등록됨).
 */
@Component
@RequiredArgsConstructor
public class GenreMapper {

    private final GenreCategoryMappingRepository mappingRepository;

    /** 매핑은 시드로만 들어가는 고정 데이터라 한 번 읽어 둔다 (후보 책마다 다시 읽지 않게) */
    private volatile List<GenreCategoryMapping> cached = List.of();

    public Optional<Genre> map(String aladinCategoryName) {
        if (aladinCategoryName == null || aladinCategoryName.isBlank()) return Optional.empty(); // 카카오는 항상 여기
        List<GenreCategoryMapping> mappings = cached;
        if (mappings.isEmpty()) cached = mappings = mappingRepository.findAllBy(); // 시드 전이면 다음에 다시 읽음
        return bestMatch(aladinCategoryName, mappings);
    }

    static Optional<Genre> bestMatch(String categoryName, List<GenreCategoryMapping> mappings) {
        if (categoryName == null || categoryName.isBlank()) {
            return Optional.empty();
        }
        String normalized = categoryName.trim();
        return mappings.stream()
                .filter(m -> normalized.startsWith(m.getCategoryPrefix()))
                .max(Comparator.comparingInt(m -> m.getCategoryPrefix().length()))
                .map(GenreCategoryMapping::getGenre);
    }
}
