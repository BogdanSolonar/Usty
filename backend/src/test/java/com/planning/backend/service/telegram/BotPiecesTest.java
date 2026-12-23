package com.planning.backend.service.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.entity.DateIdea;

// Дрібні частини бота: банка питань, меню, розклад питань тижня, дати спогадів, тексти
class BotPiecesTest {

    @Test
    void questionBankHasExactly500UniqueQuestions() throws Exception {
        QuestionBank bank = new QuestionBank();

        assertThat(bank.size()).isEqualTo(500);
        assertThat(new HashSet<>(bank.all())).hasSize(500);
        assertThat(bank.all()).allSatisfy(q -> assertThat(q).doesNotStartWith("#").endsWith("?"));
        assertThat(bank.get(1)).isEqualTo(bank.all().get(0));
    }

    @Test
    void questionBankSkipsHeadersAndBlankLines() {
        assertThat(QuestionBank.parse("# Розділ\n\n Перше? \n# Ще\nДруге?\n")).containsExactly("Перше?", "Друге?");
    }

    @Test
    void onlyThePollingBackendSpeaksAsTheBot() {
        assertThat(new TelegramClient("token", "", "", true).isActive()).isTrue();
        assertThat(new TelegramClient("token", "", "", false).isActive()).isFalse(); // локальна копія мовчить
        assertThat(new TelegramClient(" ", " ", "", true).isActive()).isFalse();
    }

    @Test
    void menuRecognisesButtonsAndCommands() {
        assertThat(BotMenu.action(BotMenu.IDEAS)).isEqualTo(BotMenu.Action.IDEAS);
        assertThat(BotMenu.action(" /ideas ")).isEqualTo(BotMenu.Action.IDEAS);
        assertThat(BotMenu.action(BotMenu.QUESTION)).isEqualTo(BotMenu.Action.QUESTION);
        assertThat(BotMenu.action("/help")).isEqualTo(BotMenu.Action.MENU);
        assertThat(BotMenu.action("/photos")).isNull();
        assertThat(BotMenu.action("/start")).isEqualTo(BotMenu.Action.MENU);
        assertThat(BotMenu.action("Каток")).isNull();
        assertThat(BotMenu.action(null)).isNull();
    }

    @Test
    void weeklyQuestionComesNextWeekInTheDaytime() {
        Instant now = ZonedDateTime.of(2026, 12, 23, 15, 0, 0, 0, WeeklyQuestions.KYIV).toInstant(); // середа
        LocalDate monday = WeeklyQuestions.nextMonday(now);
        assertThat(monday).isEqualTo(LocalDate.of(2026, 12, 28));

        Random random = new Random(42);
        for (int i = 0; i < 500; i++) {
            ZonedDateTime at = WeeklyQuestions.momentInWeek(monday, now, random).atZone(WeeklyQuestions.KYIV);
            assertThat(at.toLocalDate()).isBetween(monday, monday.plusDays(6));
            assertDaytime(at);
        }
    }

    @Test
    void firstQuestionStillThisWeekIfThereIsTime() {
        Random random = new Random(7);
        Instant wednesday = ZonedDateTime.of(2026, 12, 23, 15, 0, 0, 0, WeeklyQuestions.KYIV).toInstant();
        for (int i = 0; i < 200; i++) {
            Instant first = WeeklyQuestions.firstMoment(wednesday, random);
            ZonedDateTime at = first.atZone(WeeklyQuestions.KYIV);
            assertThat(first).isAfterOrEqualTo(wednesday.plusSeconds(3600));
            assertThat(at.toLocalDate()).isBetween(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 27));
            assertDaytime(at);
        }
        Instant lateSunday = ZonedDateTime.of(2026, 12, 27, 20, 30, 0, 0, WeeklyQuestions.KYIV).toInstant();
        for (int i = 0; i < 200; i++) {
            ZonedDateTime at = WeeklyQuestions.firstMoment(lateSunday, random).atZone(WeeklyQuestions.KYIV);
            assertThat(at.toLocalDate()).isBetween(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3));
            assertDaytime(at);
        }
    }

    private static void assertDaytime(ZonedDateTime at) {
        assertThat(at.toLocalTime()).isBetween(LocalTime.of(10, 0), LocalTime.of(21, 0));
    }

    @Test
    void memoriesAreExactlyAMonthHalfAYearAndYearsAgo() {
        Map<LocalDate, String> days = MemoryNotifier.anniversaries(LocalDate.of(2026, 12, 23));

        assertThat(days).containsEntry(LocalDate.of(2026, 11, 23), "Рівно місяць тому")
                .containsEntry(LocalDate.of(2026, 6, 23), "Рівно пів року тому")
                .containsEntry(LocalDate.of(2025, 12, 23), "Рівно рік тому")
                .containsEntry(LocalDate.of(2024, 12, 23), "Рівно 2 роки тому")
                .containsEntry(LocalDate.of(2021, 12, 23), "Рівно 5 років тому")
                .containsEntry(LocalDate.of(2014, 12, 23), "Рівно 12 років тому")
                .containsEntry(LocalDate.of(2004, 12, 23), "Рівно 22 роки тому")
                .hasSize(52);
    }

    @Test
    void shortMonthsDoNotRepeatTheSameMemory() {
        // 28 лютого + місяць = 28 березня; 29-31 березня про нього вже не нагадуємо
        assertThat(MemoryNotifier.anniversaries(LocalDate.of(2027, 3, 28))).containsKey(LocalDate.of(2027, 2, 28));
        assertThat(MemoryNotifier.anniversaries(LocalDate.of(2027, 3, 31))).doesNotContainKey(LocalDate.of(2027, 2, 28));
    }

    @Test
    void memoryCaptionNamesTheDate() {
        DateIdea date = new DateIdea();
        date.setTitle("Квадроцикли");
        date.setCompletedAt(LocalDate.of(2025, 12, 23));

        assertThat(MemoryNotifier.caption("Рівно рік тому", date))
                .contains("Рівно рік тому у вас було побачення «Квадроцикли» (23 грудня 2025)");
    }

    @Test
    void ideasListShowsOnlyIdeas() {
        assertThat(DatesListBot.text(List.of("Каток", "Квадроцикли")))
                .isEqualTo("💡 Ідеї побачень (2)\n\n• Каток\n• Квадроцикли");
        assertThat(DatesListBot.text(List.of())).startsWith("Ідей поки немає");
    }

    @Test
    void longTextIsSplitBetweenLines() {
        String line = "x".repeat(1000);
        String text = String.join("\n", line, line, line, line, line);

        List<String> parts = BotText.split(text);

        assertThat(parts).hasSize(2).allSatisfy(p -> assertThat(p.length()).isLessThanOrEqualTo(BotText.MAX_MESSAGE));
        assertThat(String.join("\n", parts)).isEqualTo(text);
    }
}

