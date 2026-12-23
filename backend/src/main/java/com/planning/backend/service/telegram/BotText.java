package com.planning.backend.service.telegram;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.planning.backend.entity.PartnerRole;
import com.planning.backend.entity.User;

// Дрібні спільні речі для текстів бота: дати по-українськи, рід дієслів, довгі повідомлення
final class BotText {

    // Telegram приймає до 4096 символів в одному повідомленні — ріжемо із запасом
    static final int MAX_MESSAGE = 3800;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("uk"));
    private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("uk"));

    private BotText() {
    }

    // "27 грудня" цього року, "27 грудня 2026" — іншого
    static String date(LocalDate date, LocalDate today) {
        return date.getYear() == today.getYear() ? DAY.format(date) : FULL.format(date);
    }

    static String fullDate(LocalDate date) {
        return FULL.format(date);
    }

    // "написав" / "написала" — за роллю в парі
    static String verb(User user, String he, String she) {
        return user.getRole() == PartnerRole.SHE ? she : he;
    }

    static String clip(String text, int max) {
        return text.codePointCount(0, text.length()) <= max ? text
                : text.substring(0, text.offsetByCodePoints(0, max - 1)) + "…";
    }

    // Довгий текст -> кілька повідомлень, різати лише між рядками
    static List<String> split(String text) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            if (current.length() + line.length() + 1 > MAX_MESSAGE && current.length() > 0) {
                parts.add(current.toString().stripTrailing());
                current.setLength(0);
            }
            current.append(clip(line, MAX_MESSAGE)).append('\n');
        }
        if (!current.isEmpty()) {
            parts.add(current.toString().stripTrailing());
        }
        return parts;
    }
}
