package org.fin.calendar;

import org.fin.instruments.Country;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérifie que chaque pays reçoit le calendrier et les horaires de sa bourse. */
@DisplayName("Calendrier et horaires choisis selon le pays")
class AlignerServiceTest {

    @ParameterizedTest
    @EnumSource(Country.class)
    @DisplayName("Toutes les bourses ferment le Vendredi saint")
    void shouldCloseOnGoodFridayEverywhere(Country country) {
        assertTrue(isHoliday(country, "2026-04-03"));
    }

    @ParameterizedTest
    @EnumSource(value = Country.class, names = {"US", "CA"}, mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("Les bourses européennes ferment aussi le lundi de Pâques")
    void shouldCloseOnEasterMondayInEurope(Country country) {
        assertTrue(isHoliday(country, "2026-04-06"));
    }

    // Une date qui distingue chaque calendrier des autres.
    @ParameterizedTest(name = "{0} le {1} : fermé = {2}")
    @CsvSource({
            "US, 2026-04-06, false", "CA, 2026-04-06, false",
            "CA, 2026-07-01, true", "GB, 2026-07-01, false",
            "GB, 2026-08-31, true", "NL, 2026-08-31, false",
            "NL, 2025-12-26, true", "US, 2025-12-26, false",
            "FR, 2026-05-01, true", "GB, 2026-05-01, false",
            "FR, 2025-12-26, true", "ES, 2025-12-26, true", "BE, 2025-12-26, true",
            "DE, 2026-12-24, true", "FR, 2026-12-24, false",
            "IT, 2025-08-15, true", "DE, 2025-08-15, false",
            "CH, 2026-05-14, true", "IT, 2026-05-14, false"
    })
    @DisplayName("Chaque pays suit les fermetures de sa bourse")
    void shouldUseCountryCalendar(Country country, String day, boolean expected) {
        assertEquals(expected, isHoliday(country, day));
    }

    // Mardi 10/03/2026, séance entière. La dernière bougie peut être coupée par la clôture (15 h 30 à 16 h en HR à New York).
    @ParameterizedTest(name = "{0} {1} : {2} à {3}, {4} bougies")
    @CsvSource({
            "TTE,  HR,   09:00, 17:00, 9",  "TTE,  MI30, 09:00, 17:00, 17",
            "TTE,  MI5,  09:00, 17:25, 102", "TTE,  MI,   09:00, 17:29, 510",
            "HSBA, HR,   08:00, 16:00, 9",  "HSBA, MI15, 08:00, 16:15, 34",
            "AAPL, HR,   09:30, 15:30, 7",  "AAPL, MI30, 09:30, 15:30, 13", "AAPL, MI, 09:30, 15:59, 390",
            "RY,   HR,   09:30, 15:30, 7",
            "NESN, HR,   09:00, 17:00, 9",  "NESN, MI5,  09:00, 17:15, 100"
    })
    @DisplayName("Les bougies attendues couvrent la séance de la bourse, comptées depuis son ouverture")
    void shouldCoverSession(Stock stock, TimeFrame timeFrame, String first, String last, int size) {
        List<LocalDateTime> dates = expectedDates(stock, timeFrame, "2026-03-10T00:00:00", "2026-03-10T23:00:00");

        assertEquals(size, dates.size());
        assertEquals(LocalDateTime.parse("2026-03-10T" + first), dates.getFirst());
        assertEquals(LocalDateTime.parse("2026-03-10T" + last), dates.getLast());
    }

    // Du jeudi 05/03 au lundi 09/03 à 11 h : le dimanche 08/03, New York passe à l'heure d'été.
    @Test
    @DisplayName("À New York, les heures restent calées sur 9 h 30 après un week-end de changement d'heure")
    void shouldKeepOpeningAcrossClockChange() {
        List<LocalDateTime> dates = expectedDates(Stock.AAPL, TimeFrame.HR, "2026-03-05T09:00:00", "2026-03-09T11:00:00");

        assertEquals(16, dates.size()); // jeudi et vendredi entiers, puis 9 h 30 et 10 h 30 lundi
        assertEquals(LocalDateTime.parse("2026-03-06T15:30"), dates.get(13));
        assertEquals(LocalDateTime.parse("2026-03-09T09:30"), dates.get(14));
    }

    // Avant l'ouverture, un lundi : la dernière bougie est celle de vendredi.
    @ParameterizedTest(name = "{0} {1} à {2} : {3}")
    @CsvSource({
            "AAPL, HR,   2026-03-16T09:29:59, 2026-03-13T15:30", "AAPL, MI30, 2026-03-16T09:29:59, 2026-03-13T15:30",
            "AAPL, HR,   2026-03-16T10:29:59, 2026-03-16T09:30", "HSBA, HR,   2026-03-16T07:59:59, 2026-03-13T16:00",
            "HSBA, HR,   2026-03-16T22:00:00, 2026-03-16T16:00"
    })
    @DisplayName("Hors séance, la dernière bougie attendue est la dernière de la séance précédente")
    void shouldEndWithLastSessionCandle(Stock stock, TimeFrame timeFrame, String end, String expected) {
        assertEquals(LocalDateTime.parse(expected), expectedDates(stock, timeFrame, "2026-03-09T00:00:00", end).getLast());
    }

    private static List<LocalDateTime> expectedDates(Instrument instrument, TimeFrame timeFrame, String start, String end) {
        ZoneId zone = instrument.getZoneIdEnum().getZoneId();
        TimeGrid grid = AlignerService.getExpectedGrid(instrument, timeFrame, LocalDateTime.parse(start).atZone(zone).toEpochSecond(),
                LocalDateTime.parse(end).atZone(zone).toEpochSecond());
        return IntStream.range(0, grid.size()).mapToObj(i -> LocalDateTime.ofInstant(Instant.ofEpochSecond(grid.getTimeStamp(i)), zone)).toList();
    }

    private static boolean isHoliday(Country country, String day) {
        ZonedDateTime date = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC);
        return AlignerService.holidaysOf(country).test(date);
    }
}
