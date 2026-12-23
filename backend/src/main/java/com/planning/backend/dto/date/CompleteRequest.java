package com.planning.backend.dto.date;

import java.time.LocalDate;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

// "Реалізовано": коли побачення відбулося і, якщо вказали, де (точка на мапі)
public record CompleteRequest(@NotNull LocalDate completedAt, @Valid PlaceRequest place) {
}
