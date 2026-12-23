package com.planning.backend.dto.letter;

import java.time.Instant;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// POST /api/letters: текст листа і коли його доставити партнерові
public record LetterRequest(@NotBlank @Size(max = 5000) String text, @NotNull @Future Instant deliverAt) {
}
