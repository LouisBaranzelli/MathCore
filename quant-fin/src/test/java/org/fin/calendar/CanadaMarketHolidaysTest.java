package org.fin.calendar;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Compare les jours calculés aux fermetures du TSX, reports compris. */
@DisplayName("Jours de fermeture de la Bourse de Toronto")
class CanadaMarketHolidaysTest {

    // Sources : https://tsx.com/en/trading/calendars-and-trading-hours/calendar (2026, 2027) et calendriers annuels du TSX
    // (2024, 2025, Noël 2022). Autres années : paquet Python exchange_calendars.
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "2020, 01-01 02-17 04-10 05-18 07-01 08-03 09-07 10-12 12-25 12-28",
            "2021, 01-01 02-15 04-02 05-24 07-01 08-02 09-06 10-11 12-27 12-28",
            "2022, 01-03 02-21 04-15 05-23 07-01 08-01 09-05 10-10 12-26 12-27",
            "2023, 01-02 02-20 04-07 05-22 07-03 08-07 09-04 10-09 12-25 12-26",
            "2024, 01-01 02-19 03-29 05-20 07-01 08-05 09-02 10-14 12-25 12-26",
            "2025, 01-01 02-17 04-18 05-19 07-01 08-04 09-01 10-13 12-25 12-26",
            "2026, 01-01 02-16 04-03 05-18 07-01 08-03 09-07 10-12 12-25 12-28",
            "2027, 01-01 02-15 03-26 05-24 07-01 08-02 09-06 10-11 12-27 12-28"
    })
    @DisplayName("Les fermetures en semaine sont exactement celles du calendrier de référence")
    void shouldMatchReferenceCalendar(int year, String monthDays) {
        List<LocalDate> expected = Arrays.stream(monthDays.split(" ")).map(day -> LocalDate.parse(year + "-" + day)).toList();

        List<LocalDate> actual = LocalDate.of(year, 1, 1).datesUntil(LocalDate.of(year + 1, 1, 1))
                .filter(day -> day.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) < 0)
                .filter(CanadaMarketHolidays::isHoliday)
                .toList();

        assertEquals(expected, actual);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-04-06", "2026-05-25", "2022-09-19", "2026-09-30", "2026-11-11", "2026-12-24"})
    @DisplayName("Lundi de Pâques, fériés fédéraux non chômés en bourse et séance écourtée sont des jours de bourse")
    void shouldStayOpen(String day) {
        assertFalse(CanadaMarketHolidays.isHoliday(LocalDate.parse(day)));
    }
}
