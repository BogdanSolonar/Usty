package com.planning.backend.service.milestones;

import java.time.LocalDate;

// Красива дата пари: "100 днів разом", "Пів року", "1 000 000 хвилин", "День закоханих"...
//   value — число з назви (100 днів -> 100, 2-га річниця -> 2, N-й День закоханих разом -> N)
public record Milestone(LocalDate date, Kind kind, long value, String title, String text) {

    public enum Kind {
        DAYS, WEEKS, MONTHS, YEARS, HOURS, MINUTES, SECONDS, HOLIDAY
    }
}
