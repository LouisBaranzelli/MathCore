package org.fin.calendar;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.series.TimeTools;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.series.timeserie.TimeFrame;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Vérifie que les bougies d'un même jour portent la même date quel que soit le fuseau de l'instrument. */
@DisplayName("CandleTimestamps : dates communes à plusieurs fuseaux")
class CandleTimestampsTest {

    // Fuseaux à l'est et à l'ouest d'UTC, et jours de changement d'heure à Paris (29/03) et New York (08/03).
    @ParameterizedTest(name = "{0} à {1}")
    @CsvSource({
            "2026-12-22, Europe/Paris",
            "2026-12-22, Europe/London",
            "2026-12-22, America/New_York",
            "2026-12-22, Asia/Tokyo",
            "2026-07-17, Europe/London",
            "2026-03-29, Europe/Paris",
            "2026-03-08, America/New_York"
    })
    @DisplayName("Une bougie journalière garde son jour local, placé à minuit UTC")
    void shouldMapDailyCandleToUtcMidnightOfLocalDate(LocalDate day, String zone) {
        assertEquals(utcMidnight(day), CandleTimestamps.toCommonTimestamp(localMidnight(day, zone), TimeFrame.D, ZoneId.of(zone)));
    }

    @ParameterizedTest(name = "{0} à {1}")
    @CsvSource({"2026-12-22, Europe/Paris", "2026-12-22, America/New_York", "2026-03-29, Europe/Paris", "2026-03-08, America/New_York"})
    @DisplayName("Une date commune journalière redevient minuit, heure locale")
    void shouldMapUtcMidnightBackToLocalMidnight(LocalDate day, String zone) {
        assertEquals(localMidnight(day, zone), CandleTimestamps.toLocalTimestamp(utcMidnight(day), TimeFrame.D, ZoneId.of(zone)));
    }

    @Test
    @DisplayName("Une bougie hebdomadaire garde la date de son vendredi")
    void shouldMapWeeklyCandleToUtcMidnightOfLocalDate() {
        LocalDate friday = LocalDate.of(2026, 12, 18);

        assertEquals(utcMidnight(friday), CandleTimestamps.toCommonTimestamp(
                localMidnight(friday, "Europe/Paris"), TimeFrame.WK, ZoneId.of("Europe/Paris")));
    }

    @ParameterizedTest
    @EnumSource(value = TimeFrame.class, names = {"MI", "MI5", "MI15", "MI30", "HR"})
    @DisplayName("Une bougie intraday garde son instant réel")
    void shouldKeepIntradayTimestamp(TimeFrame timeFrame) {
        long timestamp = TimeTools.fromZonedDateTimeToLong(ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, ZoneId.of("Europe/Paris")));

        assertEquals(timestamp, CandleTimestamps.toCommonTimestamp(timestamp, timeFrame, ZoneId.of("Europe/Paris")));
    }

    @ParameterizedTest(name = "{0} se lit dans {1}")
    @CsvSource({"D, Z", "WK, Z", "HR, America/New_York", "MI5, America/New_York"})
    @DisplayName("Une date commune se lit en UTC en D et WK, dans le fuseau de l'instrument en intraday")
    void shouldGiveReadingZone(TimeFrame timeFrame, String expected) {
        assertEquals(ZoneId.of(expected), CandleTimestamps.readingZone(timeFrame, ZoneId.of("America/New_York")));
    }

    @Test
    @DisplayName("Les grilles journalières de Paris et New York se fusionnent en une date par jour")
    void shouldMakeDailyGridsMergeable() {
        TimeGrid paris = commonDailyGrid("Europe/Paris");
        TimeGrid newYork = commonDailyGrid("America/New_York");

        assertEquals(2, TimeGridFactory.union(List.of(paris, newYork)).size());
        assertEquals(2, TimeGridFactory.intersection(List.of(paris, newYork)).size());
    }

    private static TimeGrid commonDailyGrid(String zone) {
        ZoneId zoneId = ZoneId.of(zone);
        return new IrregularTimeGrid(new long[]{
                CandleTimestamps.toCommonTimestamp(localMidnight(LocalDate.of(2026, 12, 21), zone), TimeFrame.D, zoneId),
                CandleTimestamps.toCommonTimestamp(localMidnight(LocalDate.of(2026, 12, 22), zone), TimeFrame.D, zoneId)
        });
    }

    private static long localMidnight(LocalDate day, String zone) {
        return TimeTools.fromZonedDateTimeToLong(day.atStartOfDay(ZoneId.of(zone)));
    }

    private static long utcMidnight(LocalDate day) {
        return TimeTools.fromZonedDateTimeToLong(day.atStartOfDay(ZoneOffset.UTC));
    }
}
