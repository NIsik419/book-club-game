package com.bookclub.game.reflection;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BookReflectionRepository extends JpaRepository<BookReflection, Long> {

    @EntityGraph(attributePaths = {"userBook", "userBook.book", "userBook.book.genre"})
    Optional<BookReflection> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"userBook", "userBook.book", "userBook.book.genre"})
    Optional<BookReflection> findByUserBookIdAndUserId(Long userBookId, Long userId);

    /** 이 부원과 나눈 가장 최근 독후감 (채팅 책 카드용) */
    @EntityGraph(attributePaths = {"userBook", "userBook.book"})
    Optional<BookReflection> findFirstByUserIdAndHeroineCodeOrderByIdDesc(Long userId, String heroineCode);

    boolean existsByUserBookId(Long userBookId);

    Optional<BookReflection> findByUserBookId(Long userBookId);

    boolean existsByUserIdAndTextHashAndIdNot(Long userId, String textHash, Long id);

    boolean existsByUserIdAndTextHash(Long userId, String textHash);
}
