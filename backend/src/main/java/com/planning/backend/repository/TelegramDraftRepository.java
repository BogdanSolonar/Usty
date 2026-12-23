package com.planning.backend.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.planning.backend.entity.TelegramDraft;

// Чернетки швидкого додавання через Telegram-бота
public interface TelegramDraftRepository extends JpaRepository<TelegramDraft, Long> {

    // Чернетка саме цього чату (чужу кнопку "підробити" не вийде)
    Optional<TelegramDraft> findByIdAndChatId(Long id, Long chatId);

    // "Споживає" чернетку: 1 — забрали ми, 0 — її вже використали (повторне натискання)
    @Modifying
    @Query("delete from TelegramDraft d where d.id = :id")
    int consume(Long id);

    // Прибирання забутих чернеток
    @Modifying
    @Query("delete from TelegramDraft d where d.createdAt < :before")
    int deleteOlderThan(Instant before);
}
