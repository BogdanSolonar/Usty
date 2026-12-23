package com.planning.backend.dto;

// Розміри зображення в пікселях. Фронтенд за ними ще до завантаження фото
// резервує висоту плитки в мозаїці, тож сітка не "стрибає".
public record ImageSize(int width, int height) {
}
