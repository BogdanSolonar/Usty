package com.planning.backend.dto.date;

import java.time.Instant;

import com.planning.backend.dto.user.UserResponse;
import com.planning.backend.entity.DateNote;

// Записка до побачення
public record DateNoteResponse(UserResponse author, String text, Instant updatedAt) {

    public static DateNoteResponse from(DateNote note) {
        return new DateNoteResponse(UserResponse.from(note.getAuthor()), note.getText(), note.getUpdatedAt());
    }
}
