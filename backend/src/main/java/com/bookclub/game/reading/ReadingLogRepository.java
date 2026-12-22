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

    /** 아직 다 안 읽은(읽을 책) 책 중 가장 최근에 "오늘 읽었어"를 남긴 기록 = 지금 읽는 중인 책 (채팅 책 카드용) */
    @Query("select l from ReadingLog l join fetch l.userBook ub join fetch ub.book "
            + "where l.userId = :userId and ub.status = com.bookclub.game.book.UserBookStatus.WANT_TO_READ "
            + "order by l.logDate desc, l.id desc")
    List<ReadingLog> findRecentOnUnreadBooks(@Param("userId") Long userId, org.springframework.data.domain.Pageable page);
}
