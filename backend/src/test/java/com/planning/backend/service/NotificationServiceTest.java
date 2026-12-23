package com.planning.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.planning.backend.service.NotificationService.PlannedDate;

class NotificationServiceTest {

    @Test
    void messageContainsTitleDateNoteAndInitiator() {
        String text = NotificationService.messageText(
                new PlannedDate("Пікнік у парку", LocalDate.of(2026, 12, 5), "Взяти плед", "Марічка", false));

        assertThat(text)
                .contains("Пікнік у парку")
                .contains("5 грудня 2026")
                .contains("Взяти плед")
                .contains("Марічка");
    }

    @Test
    void emptyNoteIsShownAsDash() {
        String text = NotificationService.messageText(
                new PlannedDate("Кіно", LocalDate.of(2026, 12, 5), null, "Бодя", false));
        assertThat(text).contains("Примітка: —");
    }

    @Test
    void secretDateMessageHidesTitle() {
        String text = NotificationService.messageText(
                new PlannedDate("Вечеря на даху", LocalDate.of(2026, 12, 5), "Одягнись тепло", "Бодя", true));

        assertThat(text)
                .doesNotContain("Вечеря на даху")
                .contains("таємне побачення")
                .contains("5 грудня 2026")
                .contains("Підказка: Одягнись тепло")
                .contains("Бодя");
    }
}
