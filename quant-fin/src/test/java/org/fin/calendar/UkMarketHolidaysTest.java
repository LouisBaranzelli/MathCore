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

/** Compare les jours calculés aux fermetures de Londres, reports et fériés exceptionnels compris. */
@DisplayName("Jours de fermeture de la Bourse de Londres")
class UkMarketHolidaysTest {

    // Sources : https://www.londonstockexchange.com/equities-trading/business-days (2027 et 2028, fin 2026) et calendriers
    // « LCH open days » de LSEG (2020, 2022, 2023). Autres années : paquet Python exchange_calendars.
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "2020, 01-01 04-10 04-13 05-08 05-25 08-31 12-25 12-28",
            "2021, 01-01 04-02 04-05 05-03 05-31 08-30 12-27 12-28",
            "2022, 01-03 04-15 04-18 05-02 06-02 06-03 08-29 09-19 12-26 12-27",
            "2023, 01-02 04-07 04-10 05-01 05-08 05-29 08-28 12-25 12-26",
            "2024, 01-01 03-29 04-01 05-06 05-27 08-26 12-25 12-26",
            "2025, 01-01 04-18 04-21 05-05 05-26 08-25 12-25 12-26",
            "2026, 01-01 04-03 04-06 05-04 05-25 08-31 12-25 12-28",
            "2027, 01-01 03-26 03-29 05-03 05-31 08-30 12-27 12-28",
            "2028, 01-03 04-14 04-17 05-01 05-29 08-28 12-25 12-26"
    })
    @DisplayName("Les fermetures en semaine sont exactement celles du calendrier de référence")
    void shouldMatchReferenceCalendar(int year, String monthDays) {
        List<LocalDate> expected = Arrays.stream(monthDays.split(" ")).map(day -> LocalDate.parse(year + "-" + day)).toList();

        List<LocalDate> actual = LocalDate.of(year, 1, 1).datesUntil(LocalDate.of(year + 1, 1, 1))
                .filter(day -> day.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) < 0)
                .filter(UkMarketHolidays::isHoliday)
                .toList();

        assertEquals(expected, actual);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2020-05-04", "2022-05-30", "2026-05-01", "2026-12-24", "2026-12-31"})
    @DisplayName("Fériés déplacés, 1er mai et séances écourtées sont des jours de bourse")
    void shouldStayOpen(String day) {
        assertFalse(UkMarketHolidays.isHoliday(LocalDate.parse(day)));
    }
}
