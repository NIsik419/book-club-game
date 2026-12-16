package com.bookclub.game.reading;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReadingLogRepository extends JpaRepository<ReadingLog, Long> {

    Optional<ReadingLog> findByUserBookIdAndLogDate(Long userBookId, LocalDate day);

    /** 오늘 이미 점수 받은 기록이 있는지 (점수는 하루 1번, 책 상관없이) */
    @Query("select count(l) > 0 from ReadingLog l where l.userId = :userId and l.logDate = :day and l.heroineCode is not null")
    boolean existsRewardedOn(@Param("userId") Long userId, @Param("day") LocalDate day);

    @Query("select coalesce(sum(l.genrePoints), 0) from ReadingLog l where l.userBook.id = :userBookId")
    int sumGenrePoints(@Param("userBookId") Long userBookId);

    List<ReadingLog> findAllByUserBookIdOrderByLogDateDesc(Long userBookId);
}
