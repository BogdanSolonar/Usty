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

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import com.planning.backend.client.TelegramClient;
import com.planning.backend.client.TelegramClient.Callback;
import com.planning.backend.client.TelegramClient.Document;
import com.planning.backend.client.TelegramClient.Message;
import com.planning.backend.client.TelegramClient.Photo;
import com.planning.backend.entity.BotState;
import com.planning.backend.entity.BotState.Mode;
import com.planning.backend.entity.Couple;
import com.planning.backend.entity.DateIdea;
import com.planning.backend.entity.PartnerRole;
import com.planning.backend.entity.User;
import com.planning.backend.repository.BotStateRepository;
import com.planning.backend.repository.DateRepository;
import com.planning.backend.repository.UserRepository;
import com.planning.backend.service.DatePhotoService;

// Фото до реалізованого побачення: кожне фото — у галерею, один рядок стану, "Завершити"
class DatePhotoBotTest {

    private static final long CHAT = 555L;

    private final TelegramClient telegram = mock(TelegramClient.class);
    private final BotStateRepository states = mock(BotStateRepository.class);
    private final DateRepository dates = mock(DateRepository.class);
    private final DatePhotoService photos = mock(DatePhotoService.class);
    private final DatePhotoBot bot = new DatePhotoBot(telegram, states, dates, mock(UserRepository.class), photos,
            mock(PlatformTransactionManager.class));

    private final User marichka = new User(new Couple(), "Марічка", "Марічки", PartnerRole.SHE, null, "hash");
    private BotState state;

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(marichka, "id", 2L);
        state = new BotState(marichka);
        state.start(Mode.PHOTOS, 11L);
        when(states.findByUser_Id(2L)).thenAnswer(inv -> Optional.ofNullable(state));
        when(telegram.downloadFile(anyString())).thenReturn(new byte[] { 1 });
        when(photos.addFromTelegram(eq(marichka), eq(11L), any())).thenReturn(3, 4);
        when(telegram.send(eq(CHAT), contains("Додано"), isNull(), any())).thenReturn(101L, 102L);
        DateIdea date = new DateIdea();
        date.setTitle("Квадроцикли");
        when(dates.findById(11L)).thenReturn(Optional.of(date));
    }

    @Test
    void photosGoToTheDateAndFinishSaysHowMany() throws Exception {
        assertThat(bot.isCollecting(marichka)).isTrue();

        bot.onMessage(new Message(1, CHAT, true, null, null, new Photo("p1", 1000L), "album", null), marichka);
        bot.onMessage(new Message(2, CHAT, true, null, null, null, "album", new Document("p2", "image/png", 1L)),
                marichka);

        verify(photos, times(2)).addFromTelegram(eq(marichka), eq(11L), any());
        verify(telegram).send(eq(CHAT), contains("Додано 1 фото (у галереї тепер 3)"), isNull(), any());
        verify(telegram).deleteMessage(CHAT, 101L); // старий рядок стану прибрано
        verify(telegram).send(eq(CHAT), contains("Додано 2 фото (у галереї тепер 4)"), isNull(), any());
        assertThat(state.getCounter()).isEqualTo(2);
        assertThat(state.getStatusMessageId()).isEqualTo(102L);

        bot.onCallback(new Callback("cb", 2L, CHAT, 102L, DatePhotoBot.DONE), marichka);

        verify(states).delete(state);
        verify(telegram).editMessageText(eq(CHAT), eq(102L), contains("Додано 2 фото — у галереї «Квадроцикли»"));
    }

    @Test
    void textWhileCollectingOnlyReminds() throws Exception {
        bot.onMessage(new Message(1, CHAT, true, "привіт", null, null, null, null), marichka);

        verify(photos, never()).addFromTelegram(any(), anyLong(), any());
        verify(telegram).sendMessage(eq(CHAT), contains("чекаю фото"), eq(1L), any());
    }

    @Test
    void goneDateEndsTheSession() throws Exception {
        when(photos.addFromTelegram(eq(marichka), eq(11L), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        bot.onMessage(new Message(1, CHAT, true, null, null, new Photo("p1", 1000L), null, null), marichka);

        verify(states).delete(state);
        verify(telegram).send(eq(CHAT), contains("недоступне"), eq(1L), any());
    }
}
