package org.fin.calendar;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compare les jours calculés aux calendriers publiés par le NYSE, puis vérifie les règles d'observation. */
@DisplayName("Jours de fermeture des bourses américaines")
class UsMarketHolidaysTest {

    // Source : https://www.nyse.com/trade/hours-calendars et communiqués annuels « NYSE Group Announces ... Calendar ».
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "2020, 01-01 01-20 02-17 04-10 05-25 07-03 09-07 11-26 12-25",
            "2021, 01-01 01-18 02-15 04-02 05-31 07-05 09-06 11-25 12-24",
            "2022, 01-17 02-21 04-15 05-30 06-20 07-04 09-05 11-24 12-26",
            "2023, 01-02 01-16 02-20 04-07 05-29 06-19 07-04 09-04 11-23 12-25",
            "2024, 01-01 01-15 02-19 03-29 05-27 06-19 07-04 09-02 11-28 12-25",
            "2025, 01-01 01-09 01-20 02-17 04-18 05-26 06-19 07-04 09-01 11-27 12-25",
            "2026, 01-01 01-19 02-16 04-03 05-25 06-19 07-03 09-07 11-26 12-25",
            "2027, 01-01 01-18 02-15 03-26 05-31 06-18 07-05 09-06 11-25 12-24",
            "2028, 01-17 02-21 04-14 05-29 06-19 07-04 09-04 11-23 12-25",
            "2029, 01-01 01-15 02-19 03-30 05-28 06-19 07-04 09-03 11-22 12-25"
    })
    @DisplayName("Les fermetures en semaine sont exactement celles du calendrier officiel")
    void shouldMatchOfficialCalendar(int year, String monthDays) {
        List<LocalDate> expected = Arrays.stream(monthDays.split(" ")).map(day -> LocalDate.parse(year + "-" + day)).toList();

        List<LocalDate> actual = LocalDate.of(year, 1, 1).datesUntil(LocalDate.of(year + 1, 1, 1))
                .filter(day -> day.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) < 0)
                .filter(UsMarketHolidays::isHoliday)
                .toList();

        assertEquals(expected, actual);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2021-12-31", "2022-01-03", "2027-12-31"})
    @DisplayName("Un 1er janvier tombant un samedi n'est ni avancé ni reporté")
    void shouldStayOpenAroundSaturdayNewYear(String day) {
        assertFalse(UsMarketHolidays.isHoliday(LocalDate.parse(day)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-05-01", "2026-10-12", "2026-11-11", "2026-11-27", "2026-12-24"})
    @DisplayName("1er mai, fériés fédéraux non chômés en bourse et séances écourtées sont des jours de bourse")
    void shouldStayOpen(String day) {
        assertFalse(UsMarketHolidays.isHoliday(LocalDate.parse(day)));
    }

    @Test
    @DisplayName("S'utilise comme prédicat de jours fériés de TradingBusinessDayUtil, dans le fuseau de la date")
    void shouldPlugIntoTradingBusinessDayUtil() {
        ZonedDateTime goodFriday = ZonedDateTime.of(2026, 4, 3, 23, 0, 0, 0, ZoneId.of("America/New_York"));

        assertFalse(TradingBusinessDayUtil.isBusinessDay(goodFriday, UsMarketHolidays::isHoliday));
        assertTrue(TradingBusinessDayUtil.isBusinessDay(goodFriday.minusDays(1), UsMarketHolidays::isHoliday));
    }
}
