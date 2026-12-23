package com.planning.backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.planning.backend.entity.BotState;

// Що бот зараз чекає від людини (фото до побачення / відповідь на питання тижня)
public interface BotStateRepository extends JpaRepository<BotState, Long> {

    Optional<BotState> findByUser_Id(Long userId);
}
