package com.planning.backend.service.milestones;

import java.time.LocalDate;
import java.time.Month;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.planning.backend.service.milestones.Milestone.Kind;

// Календар красивих дат пари (чистий розрахунок, без бази): від "нашої дати" start до дня day.
//
//   Дні:      50, 100, 150, 200, 250, 300, 333, 400, 444, 500, 555, 600, 700, 777, 800, 888, 900, 999,
//             1000, 1111, 1234, 1500, 2000, 2222, 2500, 3000, 3333, … 9999, 10000, 11111, 12345, 15000, 20000, 22222, 25000
//   Тижні:    100, 200, 300, 500, 1000, 1500, 2000, 2500, 3000
//   Місяці:   кожен місяць першого року, далі кожні пів року (18, 30, …) і 100-й місяць
//   Роки:     кожна річниця (5, 10, 25, 50 — з особливими назвами)
//   Години:   10 000, 20 000, 50 000, 100 000, 200 000, 250 000, 500 000
//   Хвилини:  1 000 000, 2 000 000, 5 000 000, 10 000 000, 20 000 000, 25 000 000
//   Секунди:  100 000 000, 500 000 000, 1 000 000 000, 2 000 000 000
//   Свята:    14 лютого і 1 січня (перші разом — окремими словами)
//
// Години/хвилини/секунди рахуються від початку "нашої дати": подія припадає на день, коли їх набирається.
public final class Milestones {

    private static final Set<Long> DAYS = Set.of(50L, 100L, 150L, 200L, 250L, 300L, 333L, 400L, 444L, 500L, 555L,
            600L, 700L, 777L, 800L, 888L, 900L, 999L, 1000L, 1111L, 1234L, 1500L, 2000L, 2222L, 2500L, 3000L,
            3333L, 4000L, 4444L, 5000L, 5555L, 6000L, 7000L, 7777L, 8000L, 8888L, 9000L, 9999L, 10000L,
            11111L, 12345L, 15000L, 20000L, 22222L, 25000L);
    private static final Set<Long> WEEKS = Set.of(100L, 200L, 300L, 500L, 1000L, 1500L, 2000L, 2500L, 3000L);
    private static final long[] HOURS = { 10_000, 20_000, 50_000, 100_000, 200_000, 250_000, 500_000 };
    private static final long[] MINUTES = { 1_000_000, 2_000_000, 5_000_000, 10_000_000, 20_000_000, 25_000_000 };
    private static final long[] SECONDS = { 100_000_000, 500_000_000, 1_000_000_000, 2_000_000_000 };
    private static final MonthDay VALENTINE = MonthDay.of(Month.FEBRUARY, 14);
    private static final MonthDay NEW_YEAR = MonthDay.of(Month.JANUARY, 1);

    private Milestones() {
    }

    // Усі красиві дати, що припадають саме на день day (зазвичай жодної, інколи кілька одразу)
    public static List<Milestone> on(LocalDate start, LocalDate day) {
        List<Milestone> found = new ArrayList<>();
        if (start == null || !day.isAfter(start)) {
            return found;
        }
        long days = ChronoUnit.DAYS.between(start, day);

        long months = ChronoUnit.MONTHS.between(start, day);
        if (months > 0 && start.plusMonths(months).equals(day)) {
            if (months % 12 == 0) {
                found.add(milestone(day, Kind.YEARS, months / 12));
            } else if (months < 12 || months % 6 == 0 || months == 100) {
                found.add(milestone(day, Kind.MONTHS, months));
            }
        }
        if (DAYS.contains(days)) {
            found.add(milestone(day, Kind.DAYS, days));
        }
        if (days % 7 == 0 && WEEKS.contains(days / 7)) {
            found.add(milestone(day, Kind.WEEKS, days / 7));
        }
        addIfReached(found, day, days, Kind.HOURS, HOURS, 24);
        addIfReached(found, day, days, Kind.MINUTES, MINUTES, 24 * 60);
        addIfReached(found, day, days, Kind.SECONDS, SECONDS, 24 * 60 * 60);

        MonthDay md = MonthDay.from(day);
        if (md.equals(VALENTINE) || md.equals(NEW_YEAR)) {
            found.add(milestone(day, Kind.HOLIDAY, holidayNumber(start, day, md)));
        }
        return found;
    }

    // Найближча красива дата після дня from (не включно) або null
    public static Milestone next(LocalDate start, LocalDate from) {
        List<Milestone> found = upcoming(start, from, 1);
        return found.isEmpty() ? null : found.get(0);
    }

    // Найближчі красиві дати після дня from (не включно), не далі ніж на 5 років уперед
    public static List<Milestone> upcoming(LocalDate start, LocalDate from, int limit) {
        List<Milestone> found = new ArrayList<>();
        if (start == null) {
            return found;
        }
        LocalDate day = (from.isBefore(start) ? start : from).plusDays(1);
        LocalDate until = from.plusYears(5);
        while (found.size() < limit && !day.isAfter(until)) {
            found.addAll(on(start, day));
            day = day.plusDays(1);
        }
        return found.size() > limit ? found.subList(0, limit) : found;
    }

    private static void addIfReached(List<Milestone> found, LocalDate day, long days, Kind kind, long[] values,
            long perDay) {
        for (long value : values) {
            if (value / perDay == days) {
                found.add(milestone(day, kind, value));
            }
        }
    }

    // Котре це свято разом: 1 — перше
    private static long holidayNumber(LocalDate start, LocalDate day, MonthDay holiday) {
        long n = 0;
        for (int year = start.getYear(); year <= day.getYear(); year++) {
            LocalDate date = holiday.atYear(year);
            if (date.isAfter(start) && !date.isAfter(day)) {
                n++;
            }
        }
        return n;
    }

    private static Milestone milestone(LocalDate day, Kind kind, long value) {
        return new Milestone(day, kind, value, MilestoneTexts.title(kind, value, day),
                MilestoneTexts.text(kind, value, day));
    }

    // 1 000 000 — з пробілами між тисячами (від 10 000; "1000 днів" лишається цілим)
    static String number(long n) {
        return n < 10_000 ? Long.toString(n) : String.format(Locale.ROOT, "%,d", n).replace(',', ' ');
    }
}
