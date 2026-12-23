package com.planning.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.planning.backend.dto.letter.LetterRequest;
import com.planning.backend.dto.letter.OpenedLetterResponse;
import com.planning.backend.entity.Couple;
import com.planning.backend.entity.Letter;
import com.planning.backend.entity.PartnerRole;
import com.planning.backend.entity.User;
import com.planning.backend.repository.LetterRepository;
import com.planning.backend.repository.UserRepository;
import com.planning.backend.security.CurrentUser;

// Капсула часу: лист іде партнерові і не відкривається раніше часу
class LetterServiceTest {

    private final LetterRepository letters = mock(LetterRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final LetterService service = new LetterService(letters, users, currentUser);

    private final Couple couple = new Couple();
    private final User bodya = user(1L, "Бодя", "Боді", PartnerRole.HE);
    private final User marichka = user(2L, "Марічка", "Марічки", PartnerRole.SHE);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(couple, "id", 7L);
        when(users.findByCouple_IdOrderByIdAsc(7L)).thenReturn(List.of(bodya, marichka));
        when(letters.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void letterGoesToThePartner() {
        when(currentUser.get()).thenReturn(bodya);
        ArgumentCaptor<Letter> saved = ArgumentCaptor.forClass(Letter.class);

        service.send(new LetterRequest("  Кохаю  ", Instant.now().plus(1, ChronoUnit.DAYS)));

        verify(letters).save(saved.capture());
        assertThat(saved.getValue().getRecipient()).isSameAs(marichka);
        assertThat(saved.getValue().getText()).isEqualTo("Кохаю");
    }

    @Test
    void notDeliveredLetterCannotBeOpenedEvenByRecipient() {
        Letter future = letter(Instant.now().plus(1, ChronoUnit.HOURS));
        when(letters.findByIdAndCouple_Id(5L, 7L)).thenReturn(Optional.of(future));
        when(currentUser.get()).thenReturn(marichka);

        assertStatus(() -> service.open(5L), HttpStatus.NOT_FOUND);
        assertThat(future.getOpenedAt()).isNull();
    }

    @Test
    void deliveredLetterOpensOnlyForRecipient() {
        Letter delivered = letter(Instant.now().minus(1, ChronoUnit.MINUTES));
        when(letters.findByIdAndCouple_Id(5L, 7L)).thenReturn(Optional.of(delivered));

        when(currentUser.get()).thenReturn(bodya); // автор
        assertStatus(() -> service.open(5L), HttpStatus.NOT_FOUND);

        when(currentUser.get()).thenReturn(marichka);
        OpenedLetterResponse opened = service.open(5L);
        assertThat(opened.text()).isEqualTo("Кохаю");
        assertThat(delivered.getOpenedAt()).isNotNull();
    }

    @Test
    void telegramMessageHasNoLetterText() {
        Letter l = letter(Instant.now());
        ReflectionTestUtils.setField(l, "createdAt", Instant.parse("2026-12-23T10:00:00Z"));

        String text = LetterDelivery.messageText(l);

        assertThat(text).contains("від Боді").contains("23 грудня 2026").doesNotContain("Кохаю");
    }

    private Letter letter(Instant deliverAt) {
        return new Letter(couple, bodya, marichka, "Кохаю", deliverAt);
    }

    private static void assertStatus(Runnable call, HttpStatus status) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }

    private User user(long id, String name, String genitive, PartnerRole role) {
        User user = new User(couple, name, genitive, role, null, "hash");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
