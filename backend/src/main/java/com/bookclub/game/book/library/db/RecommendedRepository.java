package com.bookclub.game.book.library.db;

import com.bookclub.game.book.library.LibraryClient.RecommendType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

interface RecommendedRepository extends JpaRepository<RecommendedRow, Long> {

    List<RecommendedRow> findBySeedIsbn13InAndTypeOrderBySeq(Collection<String> seeds, RecommendType type);

    @Modifying
    @Query("delete from RecommendedRow r where r.seedIsbn13 = :seed and r.type = :type")
    void deleteSeed(String seed, RecommendType type);
}
