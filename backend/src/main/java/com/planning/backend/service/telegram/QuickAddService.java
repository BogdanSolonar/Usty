package com.planning.backend.service.telegram;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.client.TelegramClient.Button;
import com.planning.backend.client.TelegramClient.Callback;
import com.planning.backend.client.TelegramClient.Message;
import com.planning.backend.dto.EntryRequest;
import com.planning.backend.entity.TelegramDraft;
import com.planning.backend.entity.User;
import com.planning.backend.repository.TelegramDraftRepository;
import com.planning.backend.repository.UserRepository;
import com.planning.backend.service.DateService;
import com.planning.backend.service.DreamService;
import com.planning.backend.service.ImageStorageService;
import com.planning.backend.service.WishlistService;

// Швидке додавання через бота: фото з підписом -> кнопки "куди" -> запис у спільній банці пари.
//
//   1. Повідомлення від прив'язаного користувача перевіряє QuickAddRules. Невалідне — коротке пояснення.
//   2. Валідне — чернетка в telegram_drafts і відповідь з кнопками: побачення / вішліст / мрія / скасувати.
//   3. Натискання кнопки: фото завантажується з Telegram у /uploads/covers, чернетка "споживається"
//      (рівно один раз — повторне натискання дубля не створить) і в тій самій транзакції
//      з'являється запис від імені автора в його парі (DateService/WishlistService/DreamService.createAs).
//
// Працює лише в особистому чаті з ботом і лише для людини, що вже прив'язала Telegram через запрошення.
@Service
public class QuickAddService {

    private static final Logger log = LoggerFactory.getLogger(QuickAddService.class);
    static final Duration DRAFT_TTL = Duration.ofHours(48);
    static final String PREFIX = "qa:";

    // Куди можна додати: код у кнопці, напис на кнопці, назва розділу в підтвердженні
    enum Target {
        DATE("d", "💞 Побачення", "Побачення"),
        WISH("w", "🎁 Вішліст", "Вішліст"),
        DREAM("m", "✨ Мрія", "Мрії"),
        CANCEL("x", "Скасувати", null);

        final String code;
        final String button;
        final String section;

        Target(String code, String button, String section) {
            this.code = code;
            this.button = button;
            this.section = section;
        }

        static Optional<Target> of(String code) {
            for (Target t : values()) {
                if (t.code.equals(code)) {
                    return Optional.of(t);
                }
            }
            return Optional.empty();
        }
    }

    private final TelegramClient telegram;
    private final TelegramDraftRepository drafts;
    private final UserRepository users;
    private final DateService dates;
    private final WishlistService wishes;
    private final DreamService dreams;
    private final ImageStorageService images;
    private final TransactionTemplate tx;

    // Альбом приходить кількома повідомленнями з одним media_group_id — пояснюємо лише раз
    private String lastRejectedAlbum;

    public QuickAddService(TelegramClient telegram, TelegramDraftRepository drafts, UserRepository users,
            DateService dates, WishlistService wishes, DreamService dreams, ImageStorageService images,
            PlatformTransactionManager transactions) {
        this.telegram = telegram;
        this.drafts = drafts;
        this.users = users;
        this.dates = dates;
        this.wishes = wishes;
        this.dreams = dreams;
        this.images = images;
        this.tx = new TransactionTemplate(transactions);
    }

    // Хто пише з цього чату; кілька людей на одному чаті — неоднозначно, тоді нікого
    public Optional<User> linkedUser(long chatId) {
        List<User> found = users.findByTelegramChatId(chatId);
        return found.size() == 1 ? Optional.of(found.get(0)) : Optional.empty();
    }

    // Повідомлення від прив'язаного користувача (не /start <код>)
    public void onMessage(Message message, User author) {
        long chatId = message.chatId();
        if (message.photo() == null && !message.document() && isHelp(message.text())) {
            telegram.sendMessage(chatId, "Привіт, " + author.getName() + "! 💞\n\n" + QuickAddRules.FORMAT);
            return;
        }
        if (message.mediaGroupId() != null && message.mediaGroupId().equals(lastRejectedAlbum)) {
            return; // решта фото того самого альбому — уже пояснили
        }
        QuickAddRules.Result result = QuickAddRules.check(message);
        if (!result.valid()) {
            lastRejectedAlbum = message.mediaGroupId();
            telegram.sendMessage(chatId, result.error(), message.messageId(), null);
            return;
        }
        TelegramDraft draft = drafts.save(new TelegramDraft(author, chatId, message.photo().fileId(),
                result.title(), result.description()));
        telegram.sendMessage(chatId, "«" + draft.getTitle() + "» — куди додати?", message.messageId(),
                keyboard(draft.getId()));
    }

    // Натискання кнопки під "куди додати?"
    public void onChoice(Callback callback) {
        ParsedChoice choice = parse(callback.data());
        if (choice == null || callback.chatId() == null) {
            telegram.answerCallback(callback.id(), null);
            return;
        }
        Optional<DraftView> found = tx.execute(s -> drafts.findByIdAndChatId(choice.draftId(), callback.chatId())
                .map(d -> new DraftView(d.getId(), d.getAuthor().getId(), d.getPhotoFileId(), d.getTitle(),
                        d.getDescription(), d.getCreatedAt())));
        if (found.isEmpty()) {
            telegram.answerCallback(callback.id(), "Цей запис уже додано або скасовано");
            closeButtons(callback, "Цей запис уже оброблено.");
            return;
        }
        DraftView draft = found.get();
        if (choice.target() == Target.CANCEL || draft.createdAt().isBefore(Instant.now().minus(DRAFT_TTL))) {
            boolean expired = choice.target() != Target.CANCEL;
            tx.executeWithoutResult(s -> drafts.consume(draft.id()));
            telegram.answerCallback(callback.id(), null);
            closeButtons(callback, expired
                    ? "Ця чернетка застаріла — надішли фото з підписом ще раз."
                    : "Скасовано — «" + draft.title() + "» нікуди не додано.");
            return;
        }

        // Фото тягнемо з Telegram поза транзакцією (мережа), а запис і "споживання" чернетки — разом
        String imageUrl;
        try {
            imageUrl = images.saveFromTelegram(telegram.downloadFile(draft.photoFileId()));
        } catch (IOException | RuntimeException e) {
            log.warn("Could not fetch Telegram photo for draft {}: {}", draft.id(), e.getMessage());
            telegram.answerCallback(callback.id(), "Не вдалося забрати фото з Telegram. Спробуй ще раз за хвилинку");
            return;
        }
        Boolean created = tx.execute(s -> {
            if (drafts.consume(draft.id()) == 0) {
                return false; // хтось уже встиг (повторне натискання)
            }
            User author = users.findById(draft.authorId()).orElseThrow();
            EntryRequest request = new EntryRequest(draft.title(), draft.description(), imageUrl);
            switch (choice.target()) {
                case DATE -> dates.createAs(author, request);
                case WISH -> wishes.createAs(author, request);
                case DREAM -> dreams.createAs(author, request);
                case CANCEL -> throw new IllegalStateException();
            }
            users.touchActivity(author.getId(), Instant.now()); // бот — теж активність у застосунку
            return true;
        });
        if (!Boolean.TRUE.equals(created)) {
            images.deleteIfLocal(imageUrl);
            telegram.answerCallback(callback.id(), "Цей запис уже додано");
            return;
        }
        telegram.answerCallback(callback.id(), "Додано!");
        closeButtons(callback, "✅ «" + draft.title() + "» додано в " + choice.target().section
                + ".\nЗазирни в Usty, щоб подивитися.");
    }

    // Забуті чернетки (людина так і не натиснула кнопку) — прибираємо раз на добу
    @Scheduled(cron = "0 30 4 * * *", zone = "Europe/Kyiv")
    @Transactional
    public void cleanUp() {
        int removed = drafts.deleteOlderThan(Instant.now().minus(DRAFT_TTL));
        if (removed > 0) {
            log.info("Removed {} stale Telegram drafts", removed);
        }
    }

    private record DraftView(Long id, Long authorId, String photoFileId, String title, String description,
            Instant createdAt) {
    }

    record ParsedChoice(long draftId, Target target) {
    }

    // "qa:<id чернетки>:<d|w|m|x>"
    static ParsedChoice parse(String data) {
        if (data == null || !data.startsWith(PREFIX)) {
            return null;
        }
        String[] parts = data.substring(PREFIX.length()).split(":");
        if (parts.length != 2) {
            return null;
        }
        try {
            long id = Long.parseLong(parts[0]);
            return Target.of(parts[1]).map(t -> new ParsedChoice(id, t)).orElse(null);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static List<List<Button>> keyboard(long draftId) {
        return List.of(
                List.of(button(Target.DATE, draftId), button(Target.WISH, draftId)),
                List.of(button(Target.DREAM, draftId), button(Target.CANCEL, draftId)));
    }

    private static Button button(Target target, long draftId) {
        return new Button(target.button, PREFIX + draftId + ":" + target.code);
    }

    private static boolean isHelp(String text) {
        return text != null && (text.strip().equals("/help") || text.strip().equals("/start"));
    }

    // Прибрати кнопки (і, якщо є, замінити текст), щоб натиснути вдруге вже не було на що
    private void closeButtons(Callback callback, String text) {
        if (callback.chatId() == null || callback.messageId() == null || text == null) {
            return;
        }
        try {
            telegram.editMessageText(callback.chatId(), callback.messageId(), text);
        } catch (RuntimeException e) {
            log.debug("Could not edit Telegram message: {}", e.getMessage());
        }
    }
}
