package com.planning.backend.dto.couple;

import java.time.LocalDate;
import java.util.List;

import com.planning.backend.service.milestones.Milestone;

// GET /api/couple: "наша дата" для лічильника на головній і красиві дати —
// сьогоднішні (свято на головній) і найближча наступна (інтрига: лише одна, з описом).
// togetherSince = null — адмін ще не вказав дату, лічильника немає; next = null — попереду нічого не знайшлося.
public record CoupleResponse(LocalDate togetherSince, List<Milestone> today, Milestone next) {
}
