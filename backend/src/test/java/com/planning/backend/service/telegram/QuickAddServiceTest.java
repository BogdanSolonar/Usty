package com.planning.backend.service.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.client.TelegramClient.Callback;
import com.planning.backend.client.TelegramClient.Document;
import com.planning.backend.client.TelegramClient.Message;
import com.planning.backend.client.TelegramClient.Photo;
import com.planning.backend.dto.EntryRequest;
import com.planning.backend.entity.Couple;
import com.planning.backend.entity.PartnerRole;
import com.planning.backend.entity.TelegramDraft;
import com.planning.backend.entity.User;
import com.planning.backend.repository.TelegramDraftRepository;
import com.planning.backend.repository.UserRepository;
import com.planning.backend.service.DateService;
import com.planning.backend.service.DreamService;
import com.planning.backend.service.ImageStorageService;
import com.planning.backend.service.WishlistService;

// Швидке додавання через бота: жорсткі правила входу і рівно один запис на одну чернетку
class QuickAddServiceTest {

    private static final long CHAT = 555L;

    private final TelegramClient telegram = mock(TelegramClient.class);
    private final TelegramDraftRepository drafts = mock(TelegramDraftRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final DateService dates = mock(DateService.class);
    private final WishlistService wishes = mock(WishlistService.class);
    private final DreamService dreams = mock(DreamService.class);
    private final ImageStorageService images = mock(ImageStorageService.class);
    private final QuickAddService service = new QuickAddService(telegram, drafts, users, dates, wishes, dreams,
            images, mock(PlatformTransactionManager.class));

    private final User marichka = new User(new Couple(), "Марічка", "Марічки", PartnerRole.SHE, null, "hash");
    private TelegramDraft draft;

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(marichka, "id", 2L);
        draft = new TelegramDraft(marichka, CHAT, "file-1", "Каток", "Взяти термос");
        ReflectionTestUtils.setField(draft, "id", 7L);
        ReflectionTestUtils.setField(draft, "createdAt", Instant.now());
        when(drafts.save(any())).thenAnswer(inv -> {
            TelegramDraft d = inv.getArgument(0);
            ReflectionTestUtils.setField(d, "id", 7L);
            return d;
        });
        when(drafts.findByIdAndChatId(7L, CHAT)).thenReturn(Optional.of(draft));
        when(users.findById(2L)).thenReturn(Optional.of(marichka));
        when(telegram.downloadFile("file-1")).thenReturn(new byte[] { 1 });
        when(images.saveFromTelegram(any())).thenReturn("/uploads/covers/x.jpg");
    }

    private static Message photo(String caption) {
        return new Message(10, CHAT, true, null, caption, new Photo("file-1", 1000L), null, null);
    }

    private static Callback click(String data) {
        return new Callback("cb", CHAT, CHAT, 11L, data);
    }

    // --- правила

    @Test
    void titleAndOptionalDescriptionFromCaption() {
        QuickAddRules.Result r = QuickAddRules.check(photo("  Каток  \nВзяти термос\nі ковзани"));
        assertThat(r.valid()).isTrue();
        assertThat(r.title()).isEqualTo("Каток");
        assertThat(r.description()).isEqualTo("Взяти термос\nі ковзани");
        assertThat(QuickAddRules.check(photo("Лише назва")).description()).isNull();
    }

    @Test
    void invalidInputsAreRejectedWithReason() {
        assertThat(QuickAddRules.check(new Message(1, CHAT, true, null, "Каток", new Photo("f", 1L), "album-1", null))
                .error()).contains("лише одне фото");
        assertThat(QuickAddRules.check(new Message(1, CHAT, true, null, "Каток", null, null, new Document("f", "image/jpeg", 1L))).error())
                .contains("файлом");
        assertThat(QuickAddRules.check(new Message(1, CHAT, true, "Каток", null, null, null, null)).error())
                .startsWith("Бракує фото");
        assertThat(QuickAddRules.check(photo("   ")).error()).startsWith("Бракує підпису");
        assertThat(QuickAddRules.check(photo(null)).error()).startsWith("Бракує підпису");
        assertThat(QuickAddRules.check(photo("я".repeat(51))).error()).contains("51 символів").contains("до 50");
        assertThat(QuickAddRules.check(photo("💞".repeat(50))).valid()).isTrue(); // емодзі — один символ
        assertThat(QuickAddRules.check(photo("Каток\n" + "а".repeat(1001))).error()).contains("Опис задовгий");
        assertThat(QuickAddRules.check(new Message(1, CHAT, true, null, "Каток", new Photo("f", 11L * 1024 * 1024),
                null, null)).error()).contains("завелике");
    }

    // --- сценарії

    @Test
    void validPhotoCreatesDraftAndAsksWhere() {
        service.onMessage(photo("Каток\nВзяти термос"), marichka);

        ArgumentCaptor<TelegramDraft> saved = ArgumentCaptor.forClass(TelegramDraft.class);
        verify(drafts).save(saved.capture());
        assertThat(saved.getValue().getTitle()).isEqualTo("Каток");
        assertThat(saved.getValue().getPhotoFileId()).isEqualTo("file-1");
        verify(telegram).sendMessage(eq(CHAT), eq("«Каток» — куди додати?"), eq(10L),
                eq(QuickAddService.keyboard(7L)));
    }

    @Test
    void invalidMessageGetsExplanationAndNoDraft() {
        service.onMessage(photo(""), marichka);

        verify(drafts, never()).save(any());
        verify(telegram).sendMessage(eq(CHAT), contains("Бракує підпису"), eq(10L), isNull());
    }

    @Test
    void albumIsExplainedOnlyOnce() {
        Message first = new Message(10, CHAT, true, null, "Каток", new Photo("a", 1L), "album-1", null);
        Message second = new Message(11, CHAT, true, null, null, new Photo("b", 1L), "album-1", null);

        service.onMessage(first, marichka);
        service.onMessage(second, marichka);

        verify(telegram, times(1)).sendMessage(anyLong(), contains("лише одне фото"), any(), any());
    }

    @Test
    void choosingCreatesExactlyOneEntryWithPhotoAndAuthor() {
        when(drafts.consume(7L)).thenReturn(1, 0);

        service.onChoice(click("qa:7:d"));
        service.onChoice(click("qa:7:d")); // повторне натискання

        ArgumentCaptor<EntryRequest> request = ArgumentCaptor.forClass(EntryRequest.class);
        verify(dates, times(1)).createAs(eq(marichka), request.capture());
        assertThat(request.getValue().title()).isEqualTo("Каток");
        assertThat(request.getValue().description()).isEqualTo("Взяти термос");
        assertThat(request.getValue().imageUrl()).isEqualTo("/uploads/covers/x.jpg");
        verify(images).deleteIfLocal("/uploads/covers/x.jpg"); // зайва копія фото з другого кліку
        verify(telegram).editMessageText(eq(CHAT), eq(11L), contains("додано в Побачення"));
    }

    @Test
    void wishlistAndDreamGoToTheirBanks() {
        when(drafts.consume(7L)).thenReturn(1);

        service.onChoice(click("qa:7:w"));
        service.onChoice(click("qa:7:m"));

        verify(wishes).createAs(eq(marichka), any());
        verify(dreams).createAs(eq(marichka), any());
    }

    @Test
    void cancelConsumesDraftWithoutDownloading() {
        service.onChoice(click("qa:7:x"));

        verify(drafts).consume(7L);
        verify(telegram, never()).downloadFile(anyString());
        verify(telegram).editMessageText(eq(CHAT), eq(11L), contains("Скасовано"));
    }

    @Test
    void failedDownloadKeepsDraftForRetry() {
        when(telegram.downloadFile("file-1")).thenThrow(new IllegalStateException("network"));

        service.onChoice(click("qa:7:d"));

        verify(drafts, never()).consume(anyLong());
        verify(dates, never()).createAs(any(), any());
        verify(telegram).answerCallback(eq("cb"), contains("Не вдалося"));
    }

    @Test
    void expiredOrForeignDraftCreatesNothing() {
        ReflectionTestUtils.setField(draft, "createdAt", Instant.now().minus(49, ChronoUnit.HOURS));
        service.onChoice(click("qa:7:d"));
        verify(telegram).editMessageText(eq(CHAT), eq(11L), contains("застаріла"));

        when(drafts.findByIdAndChatId(8L, CHAT)).thenReturn(Optional.empty()); // чужа або вже використана
        service.onChoice(click("qa:8:d"));

        service.onChoice(click("rubbish"));
        verify(dates, never()).createAs(any(), any());
        verify(telegram, never()).downloadFile(anyString());
    }

    @Test
    void ambiguousChatIsNotLinked() {
        when(users.findByTelegramChatId(CHAT)).thenReturn(List.of(marichka, marichka));
        assertThat(service.linkedUser(CHAT)).isEmpty();
        when(users.findByTelegramChatId(CHAT)).thenReturn(List.of(marichka));
        assertThat(service.linkedUser(CHAT)).contains(marichka);
    }
}
