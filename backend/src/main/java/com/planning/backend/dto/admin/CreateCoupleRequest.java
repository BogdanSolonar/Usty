package com.planning.backend.dto.admin;

import java.time.LocalDate;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;

// POST /api/admin/couples: хлопець і дівчина нової пари + "наша дата" (з якого дня разом)
public record CreateCoupleRequest(@NotNull @Valid PartnerRequest he, @NotNull @Valid PartnerRequest she,
        @NotNull @PastOrPresent LocalDate togetherSince) {
}
