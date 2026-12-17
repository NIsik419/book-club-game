package com.bookclub.game.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookmarkLogRepository extends JpaRepository<BookmarkLog, Long> {
    List<BookmarkLog> findTop50ByUserIdOrderByCreatedAtDescIdDesc(Long userId);
}
