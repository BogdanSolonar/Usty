package com.planning.backend.dto.letter;

import java.time.Instant;

import com.planning.backend.dto.user.UserResponse;
import com.planning.backend.entity.Letter;

// Відкритий лист: текст, від кого і коли написано
public record OpenedLetterResponse(Long id, UserResponse author, String text, Instant createdAt) {

    public static OpenedLetterResponse from(Letter letter) {
        return new OpenedLetterResponse(letter.getId(), UserResponse.from(letter.getAuthor()), letter.getText(),
                letter.getCreatedAt());
    }
}
