package com.planning.backend.service;

// Подія "побачення реалізовано" (публікує DateService.complete). Після коміту транзакції
// її слухає Telegram-бот і пропонує обом скинути фото з побачення (service/telegram/DatePhotoBot).
public record DateCompleted(Long dateId, Long coupleId) {
}
