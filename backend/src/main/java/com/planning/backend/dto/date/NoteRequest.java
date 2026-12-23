package com.planning.backend.dto.date;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// PUT /api/dates/5/notes/me: моя записка до побачення
public record NoteRequest(@NotBlank @Size(max = 1000) String text) {
}
