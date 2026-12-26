package org.fin.context;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timeserie.TimeFrame;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Vérifie qu'une date se cherche par jour en D et par semaine en WK, et que deux unités de temps ne se mélangent pas. */
@DisplayName("CandleTimeGrid : dates de bougies et unité de temps")
class CandleTimeGridTest {

    private static final ZoneId PARIS = ZoneIdEnum.EUROPE_PARIS.getZoneId();

    // Mardi 21, mercredi 22 et jeudi 23 février 2023.
    private static final CandleTimeGrid DAILY = grid(TimeFrame.D, "2023-02-21T00:00:00", "2023-02-22T00:00:00", "2023-02-23T00:00:00");
    private static final CandleTimeGrid HOURLY = grid(TimeFrame.HR, "2023-02-22T12:00:00", "2023-02-22T13:00:00", "2023-02-22T14:00:00");
    // Vendredis 10, 17 et 24 février 2023.
    private static final CandleTimeGrid WEEKLY = grid(TimeFrame.WK, "2023-02-10T00:00:00", "2023-02-17T00:00:00", "2023-02-24T00:00:00");

    @ParameterizedTest(name = "{0} à Paris : index {1}")
    @CsvSource({
            "2023-02-20T14:00:00, -1", // lundi, avant la grille
            "2023-02-21T00:00:00, 0",  // mardi à minuit : encore lundi en UTC, mais mardi à Paris
            "2023-02-21T14:00:00, 0",
            "2023-02-21T23:59:59, 0",
            "2023-02-22T14:00:00, 1",
            "2023-02-25T14:00:00, 2"   // samedi : dernière bougie, celle du jeudi
    })
    @DisplayName("En D, mardi à n'importe quelle heure donne la bougie de mardi")
    void shouldFindCandleOfSameDay(String dateTime, int expected) {
        assertEquals(expected, DAILY.floorIndex(paris(dateTime), PARIS));
    }

    // Mercredi 22/02 à 1 h à Paris, il est mardi 19 h à New York.
    @Test
    @DisplayName("En D, le jour dépend du fuseau demandé")
    void shouldUseDayOfRequestedZone() {
        long instant = paris("2023-02-22T01:00:00");

        assertEquals(1, DAILY.floorIndex(instant, PARIS));
        assertEquals(0, DAILY.floorIndex(instant, ZoneIdEnum.AMERICA_NEW_YORK.getZoneId()));
    }

    @ParameterizedTest(name = "{0} à Paris : index {1}")
    @CsvSource({
            "2023-02-05T14:00:00, -1", // dimanche, semaine précédant la grille
            "2023-02-19T14:00:00, 1",  // dimanche : semaine qui finit
            "2023-02-20T00:00:00, 2",  // lundi à minuit : nouvelle semaine
            "2023-02-22T14:00:00, 2",  // mercredi : bougie datée du vendredi suivant
            "2023-02-24T14:00:00, 2"
    })
    @DisplayName("En WK, un jour de la semaine donne la bougie de cette semaine")
    void shouldFindCandleOfSameWeek(String dateTime, int expected) {
        assertEquals(expected, WEEKLY.floorIndex(paris(dateTime), PARIS));
    }

    @ParameterizedTest(name = "{0} UTC : index {1}")
    @CsvSource({"2023-02-22T11:59:59, -1", "2023-02-22T13:00:00, 1", "2023-02-22T13:59:59, 1", "2023-02-22T14:00:00, 2"})
    @DisplayName("En HR, l'heure compte : la bougie est celle de l'heure en cours")
    void shouldFindCandleOfCurrentHour(String dateTime, int expected) {
        assertEquals(expected, HOURLY.floorIndex(utc(dateTime), PARIS));
    }

    @ParameterizedTest(name = "à {0} : index {1}")
    @CsvSource({
            "2023-02-20T12:00:00, -1", // avant la première bougie
            "2023-02-21T14:00:00, -1", // première bougie encore ouverte
            "2023-02-22T00:00:00, 0",  // clôture exacte
            "2023-02-22T14:00:00, 0",  // la bougie du 22 est ouverte
            "2023-03-01T00:00:00, 2"   // après la grille
    })
    @DisplayName("Une bougie journalière n'est connue qu'à la fin de sa journée")
    void shouldOnlySeeClosedDailyCandles(String instant, int expected) {
        assertEquals(expected, DAILY.lastClosedIndex(utc(instant)));
    }

    @ParameterizedTest(name = "à {0} : index {1}")
    @CsvSource({"2023-02-22T14:00:00, 1", "2023-02-22T14:30:00, 1", "2023-02-22T15:00:00, 2"})
    @DisplayName("Une bougie horaire n'est connue qu'une heure après sa date")
    void shouldOnlySeeClosedHourlyCandles(String instant, int expected) {
        assertEquals(expected, HOURLY.lastClosedIndex(utc(instant)));
    }

    // La bougie hebdomadaire est datée du vendredi, mais sa semaine finit le lundi à minuit.
    @ParameterizedTest(name = "à {0} : index {1}")
    @CsvSource({"2023-02-22T14:00:00, 1", "2023-02-24T14:00:00, 1", "2023-02-27T00:00:00, 2"})
    @DisplayName("Une bougie hebdomadaire n'est connue qu'à la fin de sa semaine")
    void shouldOnlySeeClosedWeeklyCandles(String instant, int expected) {
        assertEquals(expected, WEEKLY.lastClosedIndex(utc(instant)));
    }

    @Test
    @DisplayName("union et intersection gardent l'unité de temps commune")
    void shouldMergeSameTimeFrame() {
        CandleTimeGrid other = grid(TimeFrame.D, "2023-02-22T00:00:00", "2023-02-23T00:00:00", "2023-02-24T00:00:00");

        CandleTimeGrid union = CandleTimeGrid.union(List.of(DAILY, other));
        CandleTimeGrid intersection = CandleTimeGrid.intersection(List.of(DAILY, other));

        assertEquals(TimeFrame.D, union.timeFrame());
        assertEquals(4, union.grid().size());
        assertEquals(TimeFrame.D, intersection.timeFrame());
        assertEquals(2, intersection.grid().size());
    }

    @Test
    @DisplayName("union et intersection refusent deux unités de temps différentes ou une collection vide")
    void shouldRejectMixedTimeFrames() {
        assertThrows(IllegalArgumentException.class, () -> CandleTimeGrid.union(List.of(DAILY, HOURLY)));
        assertThrows(IllegalArgumentException.class, () -> CandleTimeGrid.intersection(List.of(DAILY, HOURLY)));
        assertThrows(IllegalArgumentException.class, () -> CandleTimeGrid.union(List.of()));
    }

    private static CandleTimeGrid grid(TimeFrame timeFrame, String... dates) {
        return new CandleTimeGrid(new IrregularTimeGrid(Arrays.stream(dates).mapToLong(CandleTimeGridTest::utc).toArray()), timeFrame);
    }

    private static long paris(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.EUROPE_PARIS);
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }
}
