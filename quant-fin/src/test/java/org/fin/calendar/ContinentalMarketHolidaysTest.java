package org.fin.calendar;

import org.fin.instruments.Country;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Compare les jours calculés aux calendriers publiés par Euronext, Xetra et SIX, complétés avant 2026 par exchange_calendars. */
@DisplayName("Jours de fermeture de Paris, Francfort, Milan et Zurich")
class ContinentalMarketHolidaysTest {

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "FR, 2025, 01-01 04-18 04-21 05-01 12-25 12-26",
            "FR, 2026, 01-01 04-03 04-06 05-01 12-25",
            "FR, 2027, 01-01 03-26 03-29",
            "DE, 2017, 04-14 04-17 05-01 06-05 10-03 10-31 12-25 12-26",
            "DE, 2021, 01-01 04-02 04-05 05-24 12-24 12-31",
            "DE, 2022, 04-15 04-18 12-26",
            "DE, 2025, 01-01 04-18 04-21 05-01 12-24 12-25 12-26 12-31",
            "DE, 2026, 01-01 04-03 04-06 05-01 12-24 12-25 12-31",
            "DE, 2027, 01-01 03-26 03-29 12-24 12-31",
            "IT, 2025, 01-01 04-18 04-21 05-01 08-15 12-24 12-25 12-26 12-31",
            "IT, 2026, 01-01 04-03 04-06 05-01 12-24 12-25 12-31",
            "IT, 2027, 01-01 03-26 03-29",
            "CH, 2025, 01-01 01-02 04-18 04-21 05-01 05-29 06-09 08-01 12-24 12-25 12-26 12-31",
            "CH, 2026, 01-01 01-02 04-03 04-06 05-01 05-14 05-25 12-24 12-25 12-31",
            "CH, 2027, 01-01 03-26 03-29 05-06 05-17 12-24 12-31"
    })
    @DisplayName("Les fermetures en semaine sont exactement celles du calendrier de référence")
    void shouldMatchReferenceCalendar(Country country, int year, String monthDays) {
        List<LocalDate> expected = Arrays.stream(monthDays.split(" ")).map(day -> LocalDate.parse(year + "-" + day)).toList();

        List<LocalDate> actual = LocalDate.of(year, 1, 1).datesUntil(LocalDate.of(year + 1, 1, 1))
                .filter(day -> day.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) < 0)
                .filter(day -> AlignerService.holidaysOf(country).test(day.atStartOfDay(ZoneOffset.UTC)))
                .toList();

        assertEquals(expected, actual);
    }
}
