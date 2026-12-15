package com.bookclub.game.chat;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** 최신순. 화면에 뿌릴 땐 뒤집어서 씀 */
    List<ChatMessage> findByUserIdAndHeroineCodeOrderByIdDesc(Long userId, String heroineCode, Pageable pageable);
}
