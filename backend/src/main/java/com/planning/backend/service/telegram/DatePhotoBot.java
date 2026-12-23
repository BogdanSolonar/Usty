package com.planning.backend.service.telegram;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.client.TelegramClient.Button;
import com.planning.backend.client.TelegramClient.Callback;
import com.planning.backend.client.TelegramClient.Message;
import com.planning.backend.entity.BotState;
import com.planning.backend.entity.BotState.Mode;
import com.planning.backend.entity.DateIdea;
import com.planning.backend.entity.User;
import com.planning.backend.repository.BotStateRepository;
import com.planning.backend.repository.DateRepository;
import com.planning.backend.repository.UserRepository;
import com.planning.backend.service.DateCompleted;
import com.planning.backend.service.DatePhotoService;

// Фото з побачення прямо в бот.
//
// Щойно побачення реалізовано (подія DateCompleted), бот пише обом: "Скинь фото з побачення".
// З цієї миті всі фото, які людина надсилає (поодинці чи альбомом, стиснені чи "як файл"),
// лягають у галерею саме цього побачення — з тією ж оцінкою якості, що й на сайті.
// Під повідомленням-станом кнопка "Завершити"; без неї очікування саме закінчиться через 6 годин тиші.
// Фото, скинуті пізніше, додаються вже на сайті — у галереї побачення.
@Service
public class DatePhotoBot {

    private static final Logger log = LoggerFactory.getLogger(DatePhotoBot.class);
    static final String PREFIX = "ph:";
    static final String DONE = PREFIX + "done";
    private static final Set<String> IMAGE_FILES = Set.of("image/jpeg", "image/png", "image/webp");

    private final TelegramClient telegram;
    private final BotStateRepository states;
    private final DateRepository dates;
    private final UserRepository users;
    private final DatePhotoService photos;
    private final TransactionTemplate tx;

    public DatePhotoBot(TelegramClient telegram, BotStateRepository states, DateRepository dates, UserRepository users,
            DatePhotoService photos, PlatformTransactionManager transactions) {
        this.telegram = telegram;
        this.states = states;
        this.dates = dates;
        this.users = users;
        this.photos = photos;
        this.tx = new TransactionTemplate(transactions);
    }

    // Побачення щойно реалізували на сайті — просимо фото в обох, хто прив'язав Telegram
    @Async
    @TransactionalEventListener
    public void onCompleted(DateCompleted event) {
        if (!telegram.isActive()) {
            return;
        }
        String title = tx.execute(s -> dates.findById(event.dateId()).map(DateIdea::getTitle).orElse(null));
        if (title == null) {
            return;
        }
        for (User user : users.findByCouple_IdOrderByIdAsc(event.coupleId())) {
            if (user.getTelegramChatId() == null) {
                continue;
            }
            try {
                start(user, event.dateId(), "🎉 «" + title + "» реалізовано!\n\n");
            } catch (RuntimeException e) {
                log.warn("Could not ask {} for date photos: {}", user.getId(), e.getMessage());
            }
        }
    }

    // Чи збираємо зараз фото від цієї людини
    public boolean isCollecting(User me) {
        return states.findByUser_Id(me.getId()).map(s -> s.isActive(Mode.PHOTOS, Instant.now())).orElse(false);
    }

    // Єдина кнопка — "Завершити"
    public void onCallback(Callback callback, User me) {
        telegram.answerCallback(callback.id(), null);
        if (DONE.equals(callback.data())) {
            finish(me, callback);
        }
    }

    // Повідомлення, поки збираємо фото
    public void onMessage(Message message, User me) {
        long chatId = message.chatId();
        BotState state = states.findByUser_Id(me.getId()).orElseThrow();
        String fileId = message.photo() != null ? message.photo().fileId()
                : message.document() != null && IMAGE_FILES.contains(message.document().mimeType())
                        ? message.document().fileId()
                        : null;
        if (fileId == null) {
            telegram.sendMessage(chatId, "Зараз я чекаю фото з побачення 📸 Надішли їх — або натисни «Завершити».",
                    message.messageId(), doneButton());
            return;
        }
        int total;
        try {
            total = photos.addFromTelegram(me, state.getTargetId(), telegram.downloadFile(fileId));
        } catch (ResponseStatusException e) {
            if (e.getStatusCode().value() == 404 || e.getStatusCode().value() == 409) {
                clear(me);
                telegram.send(chatId, "Це побачення вже недоступне, тож фото я не додав.", message.messageId(),
                        BotMenu.keyboard());
            } else {
                telegram.sendMessage(chatId, "Це фото не вдалося прочитати 😕 Спробуй інше.", message.messageId(), null);
            }
            return;
        } catch (IOException | RuntimeException e) {
            log.warn("Could not add Telegram photo to date {}: {}", state.getTargetId(), e.getMessage());
            telegram.sendMessage(chatId, "Не вдалося забрати це фото з Telegram. Надішли його ще раз.",
                    message.messageId(), null);
            return;
        }
        // Один рядок стану внизу чату: старий прибираємо, новий надсилаємо
        if (state.getStatusMessageId() != null) {
            try {
                telegram.deleteMessage(chatId, state.getStatusMessageId());
            } catch (RuntimeException e) {
                log.debug("Could not delete status message: {}", e.getMessage());
            }
        }
        int added = state.getCounter() + 1;
        Long statusId = telegram.send(chatId, "📸 Додано " + added + " фото (у галереї тепер " + total + ").\n"
                + "Надсилай ще — або натисни «Завершити».", null, TelegramClient.inline(doneButton()));
        tx.executeWithoutResult(s -> states.findByUser_Id(me.getId()).ifPresent(st -> {
            st.photoAdded(statusId);
            states.save(st);
        }));
    }

    private void start(User user, Long dateId, String intro) {
        long chatId = user.getTelegramChatId();
        tx.executeWithoutResult(s -> {
            BotState state = states.findByUser_Id(user.getId()).orElseGet(() -> new BotState(users.getReferenceById(user.getId())));
            state.start(Mode.PHOTOS, dateId);
            states.save(state);
        });
        Long statusId = telegram.send(chatId, intro + "Скинь сюди фото з побачення — усі знімки, які надішлеш зараз, "
                + "я додам у його галерею. Можна одразу кілька.\n\nКоли закінчиш, натисни «Завершити».", null,
                TelegramClient.inline(doneButton()));
        tx.executeWithoutResult(s -> states.findByUser_Id(user.getId()).ifPresent(st -> {
            st.setStatusMessageId(statusId);
            states.save(st);
        }));
    }

    private void finish(User me, Callback callback) {
        Optional<BotState> state = states.findByUser_Id(me.getId())
                .filter(s -> s.isActive(Mode.PHOTOS, Instant.now()));
        if (state.isEmpty()) {
            if (callback.chatId() != null && callback.messageId() != null) {
                telegram.editMessageText(callback.chatId(), callback.messageId(), "Готово 💞");
            }
            return;
        }
        Long dateId = state.get().getTargetId();
        int added = state.get().getCounter();
        clear(me);
        String title = tx.execute(s -> dates.findById(dateId).map(DateIdea::getTitle).orElse(""));
        int total = tx.execute(s -> dates.findById(dateId).map(d -> d.getPhotos().size()).orElse(0));
        String text = added == 0
                ? "Добре, без фото. Додати їх можна будь-коли на сайті, у галереї побачення."
                : "Готово! Додано " + added + " фото — у галереї «" + title + "» тепер " + total + " 💞";
        if (callback.chatId() != null && callback.messageId() != null) {
            telegram.editMessageText(callback.chatId(), callback.messageId(), text);
        }
    }

    private void clear(User me) {
        tx.executeWithoutResult(s -> states.findByUser_Id(me.getId()).ifPresent(states::delete));
    }

    private static List<List<Button>> doneButton() {
        return List.of(List.of(new Button("✅ Завершити", DONE)));
    }
}

