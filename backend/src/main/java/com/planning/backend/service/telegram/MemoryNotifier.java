package com.planning.backend.service.telegram;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.entity.Couple;
import com.planning.backend.entity.DateIdea;
import com.planning.backend.entity.DatePhoto;
import com.planning.backend.entity.DateStatus;
import com.planning.backend.repository.CoupleRepository;
import com.planning.backend.repository.DateRepository;
import com.planning.backend.service.ImageStorageService;
import com.planning.backend.service.NotificationService;

// "Спогад дня": рівно через місяць, пів року і кожен рік після побачення бот надсилає обом
// його найкраще фото (за оцінкою якості; якщо фото немає — обкладинку, а як і її немає — просто текст).
// Перевірка кожні 15 хвилин з 11:00 до 20:59 за Києвом; couples.memory_notified_on не дає повторити того ж дня.
@Service
public class MemoryNotifier {

    private static final Logger log = LoggerFactory.getLogger(MemoryNotifier.class);
    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final int MAX_YEARS = 50;
    private static final int MAX_PER_DAY = 3;

    // Спогад, готовий до відправки: підпис і (за наявності) фото з диска
    record Memory(String caption, Path photo) {
    }

    private final TelegramClient telegram;
    private final CoupleRepository couples;
    private final DateRepository dates;
    private final NotificationService notifications;
    private final ImageStorageService images;
    private final TransactionTemplate tx;

    public MemoryNotifier(TelegramClient telegram, CoupleRepository couples, DateRepository dates,
            NotificationService notifications, ImageStorageService images, PlatformTransactionManager transactions) {
        this.telegram = telegram;
        this.couples = couples;
        this.dates = dates;
        this.notifications = notifications;
        this.images = images;
        this.tx = new TransactionTemplate(transactions);
    }

    @Scheduled(cron = "0 */15 11-20 * * *", zone = "Europe/Kyiv")
    public void remind() {
        if (!telegram.isActive()) {
            return;
        }
        LocalDate today = LocalDate.now(KYIV);
        for (Long coupleId : tx.execute(s -> couples.findAll().stream()
                .filter(c -> !today.equals(c.getMemoryNotifiedOn()))
                .map(Couple::getId).toList())) {
            try {
                remind(coupleId, today);
            } catch (RuntimeException e) {
                log.warn("Memory of the day for couple {} failed: {}", coupleId, e.getMessage());
            }
        }
    }

    void remind(Long coupleId, LocalDate today) {
        List<Memory> memories = tx.execute(s -> {
            Map<LocalDate, String> days = anniversaries(today);
            List<Memory> found = dates.findByCouple_IdAndStatusAndCompletedAtIn(coupleId, DateStatus.COMPLETED, days.keySet())
                    .stream()
                    .sorted(Comparator.comparing(DateIdea::getCompletedAt))
                    .limit(MAX_PER_DAY)
                    .map(d -> new Memory(caption(days.get(d.getCompletedAt()), d), bestPhoto(d)))
                    .toList();
            if (!found.isEmpty()) {
                couples.findById(coupleId).ifPresent(c -> c.setMemoryNotifiedOn(today));
            }
            return found;
        });
        if (memories.isEmpty()) {
            return;
        }
        List<Long> chats = notifications.recipients(coupleId);
        for (Memory memory : memories) {
            for (Long chat : chats) {
                send(chat, memory);
            }
        }
    }

    // Дні, що були рівно місяць, пів року, рік, два… тому — і як про це сказати
    static Map<LocalDate, String> anniversaries(LocalDate today) {
        Map<LocalDate, String> days = new LinkedHashMap<>();
        exact(days, today.minusMonths(1), today.minusMonths(1).plusMonths(1), today, "Рівно місяць тому");
        exact(days, today.minusMonths(6), today.minusMonths(6).plusMonths(6), today, "Рівно пів року тому");
        for (int years = 1; years <= MAX_YEARS; years++) {
            LocalDate day = today.minusYears(years);
            exact(days, day, day.plusYears(years), today, "Рівно " + years(years) + " тому");
        }
        return days;
    }

    // 31 березня мінус місяць = 28 лютого, як і 28-30 березня: таку дату беремо лише в той день,
    // коли вона справді "рівно" (28 лютого + місяць = 28 березня), — щоб спогад не прийшов кілька днів поспіль
    private static void exact(Map<LocalDate, String> days, LocalDate day, LocalDate back, LocalDate today, String when) {
        if (back.equals(today)) {
            days.putIfAbsent(day, when);
        }
    }

    private static String years(int n) {
        if (n == 1) {
            return "рік";
        }
        int mod10 = n % 10, mod100 = n % 100;
        String word = mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14) ? "роки" : "років";
        return n + " " + word;
    }

    static String caption(String when, DateIdea date) {
        return "📸 Спогад дня\n\n" + when + " у вас було побачення «" + date.getTitle() + "» ("
                + BotText.fullDate(date.getCompletedAt()) + ").\nПам'ятаєте, як це було? 💞";
    }

    // Найкраще фото з галереї, інакше обкладинка; лише наші локальні файли
    private Path bestPhoto(DateIdea date) {
        List<String> candidates = new ArrayList<>();
        date.getPhotos().stream()
                .sorted(Comparator.comparing(DatePhoto::getQualityScore, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(DatePhoto::getPhotoUrl)
                .forEach(candidates::add);
        if (date.getCoverImageUrl() != null) {
            candidates.add(date.getCoverImageUrl());
        }
        return candidates.stream().map(images::toLocalFile)
                .filter(p -> p != null && Files.isRegularFile(p))
                .findFirst().orElse(null);
    }

    private void send(long chatId, Memory memory) {
        try {
            if (memory.photo() != null) {
                telegram.sendPhoto(chatId, Files.readAllBytes(memory.photo()), memory.photo().getFileName().toString(),
                        memory.caption());
                return;
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not send memory photo to {}: {}", chatId, e.getMessage());
        }
        try {
            telegram.sendMessage(chatId, memory.caption());
        } catch (RuntimeException e) {
            log.warn("Could not send memory to {}: {}", chatId, e.getMessage());
        }
    }
}
