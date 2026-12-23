package com.planning.backend.dto.letter;

import java.time.Instant;

import com.planning.backend.dto.user.UserResponse;
import com.planning.backend.entity.Letter;

// Запечатаний конвертик на головній: від кого і коли написано. Тексту тут немає —
// він приходить лише тоді, коли конверт відкривають (OpenedLetterResponse).
public record SealedLetterResponse(Long id, UserResponse author, Instant createdAt) {

    public static SealedLetterResponse from(Letter letter) {
        return new SealedLetterResponse(letter.getId(), UserResponse.from(letter.getAuthor()), letter.getCreatedAt());
    }
}
