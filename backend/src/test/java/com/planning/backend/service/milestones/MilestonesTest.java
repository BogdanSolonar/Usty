package com.planning.backend.service.milestones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planning.backend.entity.Couple;
import com.planning.backend.repository.CoupleRepository;
import com.planning.backend.service.NotificationService;
import com.planning.backend.service.milestones.Milestone.Kind;

// Красиві дати від 10.10.2026
class MilestonesTest {

    private static final LocalDate START = LocalDate.of(2026, 10, 10);

    private static List<String> titlesOn(LocalDate day) {
        return Milestones.on(START, day).stream().map(Milestone::title).toList();
    }

    @Test
    void daysMonthsAndYears() {
        assertThat(titlesOn(LocalDate.of(2027, 1, 18))).containsExactly("100 наших днів");
        assertThat(titlesOn(LocalDate.of(2026, 11, 10))).containsExactly("Наш перший місяць");
        assertThat(titlesOn(LocalDate.of(2027, 1, 10))).containsExactly("3 наші місяці");
        assertThat(titlesOn(LocalDate.of(2027, 4, 10))).containsExactly("Наші пів року");
        assertThat(titlesOn(LocalDate.of(2027, 10, 10))).containsExactly("Наша перша річниця");
        assertThat(titlesOn(LocalDate.of(2028, 4, 10))).containsExactly("Наші півтора року");
        assertThat(titlesOn(LocalDate.of(2028, 10, 10))).containsExactly("Наші 2 роки — річниця");
        assertThat(titlesOn(START.plusDays(1000))).contains("1000 наших днів");
    }

    @Test
    void afterTheFirstYearOnlyHalfYearsAreMonthly() {
        assertThat(titlesOn(LocalDate.of(2027, 11, 10))).isEmpty(); // 13 місяців — без привітання
        assertThat(titlesOn(LocalDate.of(2029, 4, 10))).containsExactly("Наші 2,5 року");
    }

    @Test
    void hoursMinutesAndSeconds() {
        assertThat(titlesOn(START.plusDays(416))).contains("10 000 наших годин");
        assertThat(titlesOn(START.plusDays(694))).contains("1 000 000 наших хвилин");
        assertThat(titlesOn(START.plusDays(1157))).contains("100 000 000 наших секунд");
    }

    @Test
    void holidaysKnowWhichOneTogether() {
        assertThat(titlesOn(LocalDate.of(2027, 2, 14))).containsExactly("Наш перший День закоханих");
        assertThat(titlesOn(LocalDate.of(2028, 2, 14))).containsExactly("Наш другий День закоханих");
        assertThat(titlesOn(LocalDate.of(2027, 1, 1))).containsExactly("Наш перший Новий рік");
    }

    @Test
    void ordinaryDayHasNothingAndEveryMilestoneHasText() {
        assertThat(titlesOn(LocalDate.of(2026, 12, 23))).isEmpty();
        assertThat(Milestones.on(START, START)).isEmpty();
        assertThat(Milestones.upcoming(START, START, 200)).allSatisfy(m -> assertThat(m.text()).isNotBlank());
    }

    @Test
    void upcomingAreInOrder() {
        List<Milestone> next = Milestones.upcoming(START, LocalDate.of(2026, 12, 23), 3);

        assertThat(next).extracting(Milestone::date).containsExactly(
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 18));
        assertThat(next.get(2).kind()).isEqualTo(Kind.DAYS);
        assertThat(Milestones.upcoming(null, LocalDate.of(2026, 12, 23), 3)).isEmpty();
        assertThat(Milestones.next(START, LocalDate.of(2026, 12, 23)).title()).isEqualTo("Наш перший Новий рік");
    }

    @Test
    void farFutureDatesAndSpecialAnniversaries() {
        assertThat(titlesOn(LocalDate.of(2051, 10, 10))).containsExactly("Наше срібне весілля — 25 років");
        assertThat(titlesOn(START.plusDays(20000))).contains("20 000 наших днів");
        assertThat(titlesOn(START.plusDays(23148))).contains("2 000 000 000 наших секунд");
        assertThat(titlesOn(LocalDate.of(2036, 1, 1))).containsExactly("Наш десятий Новий рік разом");
        assertThat(titlesOn(LocalDate.of(2037, 1, 1))).containsExactly("Наш 11-й Новий рік разом");
    }

    @Test
    void ukrainianPlurals() {
        assertThat(MilestoneTexts.plural(1, "день", "дні", "днів")).isEqualTo("день");
        assertThat(MilestoneTexts.plural(22, "день", "дні", "днів")).isEqualTo("дні");
        assertThat(MilestoneTexts.plural(25, "день", "дні", "днів")).isEqualTo("днів");
        assertThat(MilestoneTexts.plural(11, "день", "дні", "днів")).isEqualTo("днів");
        assertThat(MilestoneTexts.plural(111, "день", "дні", "днів")).isEqualTo("днів");
        assertThat(MilestoneTexts.plural(121, "день", "дні", "днів")).isEqualTo("день");
    }

    @Test
    void notifierGreetsOncePerDay() {
        CoupleRepository couples = mock(CoupleRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        Couple couple = new Couple();
        couple.setTogetherSince(START);
        when(couples.findByTogetherSinceIsNotNull()).thenReturn(List.of(couple));
        MilestoneNotifier notifier = new MilestoneNotifier(couples, notifications);
        LocalDate hundred = LocalDate.of(2027, 1, 18);

        notifier.greet(LocalDate.of(2026, 12, 23)); // звичайний день — тиша
        notifier.greet(hundred);
        notifier.greet(hundred);

        verify(notifications, times(1)).send(anyString(), anyList());
        assertThat(couple.getMilestoneNotifiedOn()).isEqualTo(hundred);
        assertThat(MilestoneNotifier.messageText(Milestones.on(START, hundred)))
                .contains("100 наших днів").contains("Наша перша сотня").doesNotContain("Usty");
    }
}
