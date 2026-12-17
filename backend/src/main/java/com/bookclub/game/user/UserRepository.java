package com.bookclub.game.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** 책갈피 차감 (잔액 부족 시 0건 갱신 → 동시 구매에서도 음수 방지) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE users SET bookmarks = bookmarks - :price WHERE id = :id AND bookmarks >= :price", nativeQuery = true)
    int spendBookmarks(@Param("id") Long id, @Param("price") int price);
}
