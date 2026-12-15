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

    public Optional<Genre> map(String aladinCategoryName) {
        return bestMatch(aladinCategoryName, mappingRepository.findAllBy());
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
