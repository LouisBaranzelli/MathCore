package org.fin.calendar;

import org.fin.instruments.Country;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérifie que chaque pays reçoit le calendrier de sa bourse. */
@DisplayName("Calendrier de fermeture choisi selon le pays")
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
            "FR, 2026-05-01, true", "GB, 2026-05-01, false"
    })
    @DisplayName("Chaque pays suit les fermetures de sa bourse")
    void shouldUseCountryCalendar(Country country, String day, boolean expected) {
        assertEquals(expected, isHoliday(country, day));
    }

    private static boolean isHoliday(Country country, String day) {
        ZonedDateTime date = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC);
        return AlignerService.holidaysOf(country).test(date);
    }
}
