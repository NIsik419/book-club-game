package com.bookclub.game.card;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserCardRepository extends JpaRepository<UserCard, Long> {

    List<UserCard> findAllByUserIdOrderByObtainedAtAscIdAsc(Long userId);

    List<UserCard> findAllByUserIdAndSeenFalseOrderByObtainedAtAscIdAsc(Long userId);

    List<UserCard> findAllByUserIdAndHeroineCode(Long userId, String heroineCode);

    boolean existsByUserIdAndCardCode(Long userId, String cardCode);

    java.util.Optional<UserCard> findByUserIdAndCardCode(Long userId, String cardCode);
}
