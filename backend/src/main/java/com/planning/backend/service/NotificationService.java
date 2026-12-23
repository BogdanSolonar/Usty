package com.planning.backend.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.entity.User;
import com.planning.backend.repository.UserRepository;

// Сповіщення в Telegram про заплановане побачення — обом з пари, хто прив'язав бота.
// Надсилання працює у фоні (@Async): користувач не чекає на Telegram, а якщо Telegram недоступний —
// побачення все одно збережене, помилка лише пишеться в лог.
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("d MMMM yyyy (EEEE)", Locale.forLanguageTag("uk"));

    // Усе, що потрібно для тексту повідомлення (без сутностей JPA — їх не можна читати в іншому потоці)
    // secret = true — таємне побачення: у повідомленні немає назви, а примітка стає підказкою
    public record PlannedDate(String title, LocalDate date, String note, String initiator, boolean secret) {
    }

    private final TelegramClient telegram;
    private final UserRepository users;

    public NotificationService(TelegramClient telegram, UserRepository users) {
        this.telegram = telegram;
        this.users = users;
    }

    // Кому слати: чати обох з пари, які натиснули /start у боті.
    // Поки ніхто з пари адміна не прив'язав бота — старий спільний чат із secrets.properties.
    public List<Long> recipients(Long coupleId) {
        List<User> couple = users.findByCouple_IdOrderByIdAsc(coupleId);
        List<Long> chats = couple.stream().map(User::getTelegramChatId).filter(Objects::nonNull).distinct().toList();
        if (chats.isEmpty() && couple.stream().anyMatch(User::isAdmin)) {
            return telegram.defaultChatId().map(List::of).orElse(List.of());
        }
        return chats;
    }

    // Чат другої людини з моєї пари (записки до побачень)
    public List<Long> partnerChats(User me) {
        return users.findByCouple_IdOrderByIdAsc(me.getCoupleId()).stream()
                .filter(u -> !u.getId().equals(me.getId()))
                .map(User::getTelegramChatId)
                .filter(Objects::nonNull)
                .toList();
    }

    // Telegram-чат однієї людини (листи з капсули часу, записки) — порожньо, якщо бота не прив'язано
    public List<Long> chatOf(User user) {
        return user.getTelegramChatId() == null ? List.of() : List.of(user.getTelegramChatId());
    }

    @Async
    public void datePlanned(PlannedDate planned, List<Long> chatIds) {
        deliver(messageText(planned), chatIds);
    }

    // Будь-яке готове повідомлення (красиві дати, листи, записки) — так само у фоні
    @Async
    public void send(String text, List<Long> chatIds) {
        deliver(text, chatIds);
    }

    private void deliver(String text, List<Long> chatIds) {
        if (!telegram.isEnabled() || chatIds.isEmpty()) {
            log.info("No Telegram recipients: skipping notification");
            return;
        }
        for (Long chatId : chatIds) {
            try {
                telegram.sendMessage(chatId, text);
            } catch (RuntimeException e) {
                log.warn("Telegram notification to chat {} failed: {}", chatId, e.getMessage());
            }
        }
    }

    static String messageText(PlannedDate planned) {
        String note = planned.note() == null || planned.note().isBlank() ? "—" : planned.note();
        if (planned.secret()) {
            return "🤫 Заплановано таємне побачення!\n\n"
                    + "💫 Що саме — сюрприз, дізнаєтесь на місці\n"
                    + "📅 Дата: " + DATE_FORMAT.format(planned.date()) + "\n"
                    + "💭 Підказка: " + note + "\n"
                    + "🙋 Ініціатор: " + planned.initiator();
        }
        return "❤ Заплановано побачення!\n\n"
                + "💫 Побачення: " + planned.title() + "\n"
                + "📅 Дата: " + DATE_FORMAT.format(planned.date()) + "\n"
                + "💭 Примітка: " + note + "\n"
                + "🙋 Ініціатор: " + planned.initiator();
    }
}
