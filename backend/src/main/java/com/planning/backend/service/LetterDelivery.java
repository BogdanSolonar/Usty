package com.planning.backend.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.planning.backend.entity.Letter;
import com.planning.backend.entity.PartnerRole;
import com.planning.backend.entity.User;
import com.planning.backend.repository.LetterRepository;

// Щохвилини: листи, чий час настав, -> повідомлення отримувачу в Telegram (без тексту — лише що лист є).
// notified_at не дає повідомити двічі; якщо сервер був вимкнений, повідомлення прийде одразу після старту.
@Component
public class LetterDelivery {

    private static final DateTimeFormatter WRITTEN = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("uk"))
            .withZone(ZoneId.of("Europe/Kyiv"));

    private final LetterRepository letters;
    private final NotificationService notifications;

    public LetterDelivery(LetterRepository letters, NotificationService notifications) {
        this.letters = letters;
        this.notifications = notifications;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 20_000)
    @Transactional
    public void deliver() {
        Instant now = Instant.now();
        for (Letter letter : letters.findByDeliverAtLessThanEqualAndNotifiedAtIsNull(now)) {
            notifications.send(messageText(letter), notifications.chatOf(letter.getRecipient()));
            letter.setNotifiedAt(now);
        }
    }

    static String messageText(Letter letter) {
        User author = letter.getAuthor();
        boolean she = author.getRole() == PartnerRole.SHE;
        return "💌 Тобі лист від " + (author.getNameGenitive() == null ? author.getName() : author.getNameGenitive())
                + " з капсули часу!\n\n"
                + (she ? "Вона написала" : "Він написав") + " його " + WRITTEN.format(letter.getCreatedAt())
                + " і попросив" + (she ? "ла" : "") + " доставити саме зараз.\n"
                + "Зайди в Usty — конвертик чекає на головній.";
    }
}
