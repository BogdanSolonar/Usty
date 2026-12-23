package com.planning.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.planning.backend.dto.date.CompleteRequest;
import com.planning.backend.dto.date.DateResponse;
import com.planning.backend.dto.date.PlanRequest;
import com.planning.backend.entity.Couple;
import com.planning.backend.entity.DateIdea;
import com.planning.backend.entity.DateStatus;
import com.planning.backend.entity.PartnerRole;
import com.planning.backend.entity.User;
import com.planning.backend.repository.DateRepository;
import com.planning.backend.security.CurrentUser;

// Таємне побачення: партнер не отримує його змісту, а ідея лишається серед ідей
class DateServiceTest {

    private final DateRepository dates = mock(DateRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final DateService service = new DateService(dates, currentUser, mock(ImageStorageService.class),
            mock(DatePhotoService.class), notifications, mock(ImageSizeService.class));

    private final Couple couple = new Couple();
    private final User bodya = user(1L, "Бодя", PartnerRole.HE);
    private final User marichka = user(2L, "Марічка", PartnerRole.SHE);
    private DateIdea secretDate;
    private DateIdea idea;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(couple, "id", 7L);
        secretDate = date(10L, "Вечеря на даху");
        secretDate.setStatus(DateStatus.PLANNED);
        secretDate.setPlannedDate(LocalDate.now().plusDays(3));
        secretDate.setPlannedNote("Одягнись тепло");
        secretDate.setInitiatedBy(bodya);
        secretDate.setSecret(true);
        idea = date(11L, "Кіно");
        when(dates.findByCouple_IdAndStatusInOrderByCreatedAtDesc(eq(7L), any())).thenReturn(List.of(secretDate, idea));
        when(dates.findByIdAndCouple_Id(anyLong(), eq(7L))).thenAnswer(inv -> Optional.ofNullable(
                switch (((Long) inv.getArgument(0)).intValue()) {
                    case 10 -> secretDate;
                    case 11 -> idea;
                    default -> null;
                }));
    }

    @Test
    void partnerSeesOnlyMaskedSecretAndTheIdeaAsUntouched() {
        login(marichka);

        List<DateResponse> active = service.active();

        assertThat(active).hasSize(3);
        DateResponse hidden = active.get(0);
        assertThat(hidden.hidden()).isTrue();
        assertThat(hidden.id()).isNegative();
        assertThat(hidden.title()).isEqualTo("Таємне побачення");
        assertThat(hidden.coverImageUrl()).isNull();
        assertThat(hidden.description()).isNull();
        assertThat(hidden.createdAt()).isNull();
        assertThat(hidden.plannedNote()).isEqualTo("Одягнись тепло");
        assertThat(hidden.initiatedBy().id()).isEqualTo(1L);
        assertThat(active).noneMatch(d -> d.hidden() && "Вечеря на даху".equals(d.title()));

        DateResponse decoy = active.get(1);
        assertThat(decoy.id()).isEqualTo(10L);
        assertThat(decoy.status()).isEqualTo(DateStatus.IDEA);
        assertThat(decoy.plannedDate()).isNull();
        assertThat(decoy.plannedNote()).isNull();
        assertThat(decoy.initiatedBy()).isNull();
        assertThat(decoy.secret()).isFalse();

        assertThat(service.get(10L).status()).isEqualTo(DateStatus.IDEA);
    }

    @Test
    void initiatorSeesTheSecretDateInFull() {
        login(bodya);

        List<DateResponse> active = service.active();

        assertThat(active).hasSize(2);
        assertThat(active.get(0).title()).isEqualTo("Вечеря на даху");
        assertThat(active.get(0).secret()).isTrue();
        assertThat(active.get(0).hidden()).isFalse();
        assertThat(active.get(0).status()).isEqualTo(DateStatus.PLANNED);
    }

    @Test
    void partnerCannotChangeTheSecretIdea() {
        login(marichka);
        PlanRequest plan = new PlanRequest(LocalDate.now().plusDays(1), null, false);

        assertConflict(() -> service.plan(10L, plan));
        assertConflict(() -> service.cancelPlan(10L));
        assertConflict(() -> service.complete(10L, new CompleteRequest(LocalDate.now())));
        assertConflict(() -> service.delete(10L));
        assertThat(secretDate.getTitle()).isEqualTo("Вечеря на даху");
        assertThat(secretDate.getStatus()).isEqualTo(DateStatus.PLANNED);
    }

    @Test
    void completingRevealsTheSecret() {
        login(bodya);

        DateResponse done = service.complete(10L, new CompleteRequest(LocalDate.now()));

        assertThat(done.status()).isEqualTo(DateStatus.COMPLETED);
        assertThat(done.secret()).isFalse();
        assertThat(secretDate.isSecret()).isFalse();
    }

    @Test
    void secretPlanSendsNotificationWithoutTitle() {
        login(marichka);

        DateResponse planned = service.plan(11L, new PlanRequest(LocalDate.now().plusDays(2), "Сюрприз", true));

        assertThat(planned.secret()).isTrue();
        verify(notifications).datePlanned(argThat(p -> p.secret() && p.title().equals("Кіно")), any());
    }

    private void login(User user) {
        when(currentUser.get()).thenReturn(user);
        when(currentUser.coupleId()).thenReturn(7L);
    }

    private void assertConflict(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    private User user(long id, String name, PartnerRole role) {
        User user = new User(couple, name, name, role, null, "hash");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private DateIdea date(long id, String title) {
        DateIdea date = new DateIdea();
        ReflectionTestUtils.setField(date, "id", id);
        date.setCouple(couple);
        date.setTitle(title);
        date.setCreatedBy(bodya);
        return date;
    }
}
