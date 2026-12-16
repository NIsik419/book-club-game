package com.bookclub.game.book;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface UserBookRepository extends JpaRepository<UserBook, Long> {

    @EntityGraph(attributePaths = {"book", "book.genre"})
    List<UserBook> findAllByUserIdAndStatusOrderByCreatedAtDesc(Long userId, UserBookStatus status);

    @EntityGraph(attributePaths = {"book", "book.genre"})
    Optional<UserBook> findByIdAndUserId(Long id, Long userId);

    Optional<UserBook> findByUserIdAndBookIsbn13(Long userId, String isbn13);

    long countByUserIdAndStatus(Long userId, UserBookStatus status);

    /** 오늘 몇 번째로 다 읽은 책인지 (같은 날 두 번째부터 장르 점수 절반) */
    long countByUserIdAndStatusAndReadAtGreaterThanEqual(Long userId, UserBookStatus status, java.time.LocalDateTime since);

    @Query("select ub.book.isbn13 from UserBook ub where ub.user.id = :userId")
    Set<String> findAllIsbnByUserId(@Param("userId") Long userId);
}
