package com.planning.backend.dto.admin;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;

// PUT /api/admin/couples/3/together-since: змінити "нашу дату" пари
public record TogetherSinceRequest(@NotNull @PastOrPresent LocalDate togetherSince) {
}
