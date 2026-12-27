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

/** Compare les jours calculés aux calendriers publiés par Euronext. */
@DisplayName("Jours de fermeture d'Euronext Amsterdam")
class NetherlandsMarketHolidaysTest {

    // Source : https://live.euronext.com/en/resources/trading-hours-holidays
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "2019, 01-01 04-19 04-22 05-01 12-25 12-26",
            "2020, 01-01 04-10 04-13 05-01 12-25",
            "2021, 01-01 04-02 04-05",
            "2022, 04-15 04-18 12-26",
            "2023, 04-07 04-10 05-01 12-25 12-26",
            "2024, 01-01 03-29 04-01 05-01 12-25 12-26",
            "2025, 01-01 04-18 04-21 05-01 12-25 12-26",
            "2026, 01-01 04-03 04-06 05-01 12-25",
            "2027, 01-01 03-26 03-29"
    })
    @DisplayName("Les fermetures en semaine sont exactement celles du calendrier de référence")
    void shouldMatchReferenceCalendar(int year, String monthDays) {
        List<LocalDate> expected = Arrays.stream(monthDays.split(" ")).map(day -> LocalDate.parse(year + "-" + day)).toList();

        List<LocalDate> actual = LocalDate.of(year, 1, 1).datesUntil(LocalDate.of(year + 1, 1, 1))
                .filter(day -> day.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) < 0)
                .filter(NetherlandsMarketHolidays::isHoliday)
                .toList();

        assertEquals(expected, actual);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-04-27", "2026-05-14", "2026-05-25", "2026-12-24", "2026-12-28", "2026-12-31"})
    @DisplayName("Jour du Roi, Ascension, Pentecôte et séances écourtées sont des jours de bourse, sans report des week-ends")
    void shouldStayOpen(String day) {
        assertFalse(NetherlandsMarketHolidays.isHoliday(LocalDate.parse(day)));
    }
}
