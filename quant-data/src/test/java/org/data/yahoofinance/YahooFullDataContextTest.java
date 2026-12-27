package org.data.yahoofinance;

import org.data.csv.CsvInstrumentDataBase;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.CommonGridMode;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contexte chargé par le vrai Yahoo à Paris, Londres et New York, comparé à des valeurs écrites en dur. Heures en UTC.
 * <p>
 * Clôtures relevées sur investing.com. Yahoo ne garde les heures que 730 jours : tests HR valables jusqu'en octobre 2028.
 */
@DisplayName("FullDataContext chargé par Yahoo")
class YahooFullDataContextTest {

    private static final double DELTA = 0.02;

    @TempDir
    Path csvDirectory;

    @Test
    @DisplayName("En D, les trois pays ont les cinq clôtures de la semaine du 14 décembre 2026")
    void shouldLoadDailyCloses() throws DataContextException {
        FullDataContext context = load("2026-12-13T12:00:00", "2026-12-19T00:00:00", CommonGridMode.INTERSECTION, 0.05,
                List.of(TimeFrame.D), Stock.TTE, Stock.HSBA, Stock.AAPL);

        assertEquals(List.of("2026-12-14T00:00Z", "2026-12-15T00:00Z", "2026-12-16T00:00Z", "2026-12-17T00:00Z", "2026-12-18T00:00Z"),
                dates(context, Stock.TTE, TimeFrame.D));
        assertArrayEquals(new double[]{76.00, 73.91, 73.80, 75.31, 76.57}, closes(context, Stock.TTE, TimeFrame.D), DELTA);
        assertArrayEquals(new double[]{1215.20, 1180.20, 1154.60, 1175.80, 1192.00}, closes(context, Stock.HSBA, TimeFrame.D), DELTA);
        assertArrayEquals(new double[]{332.67, 327.68, 326.57, 328.73, 337.76}, closes(context, Stock.AAPL, TimeFrame.D), DELTA);
    }

    @Test
    @DisplayName("En WK, chaque semaine est datée du vendredi et finit à la clôture du vendredi")
    void shouldLoadWeeklyCloses() throws DataContextException {
        FullDataContext context = load("2026-12-06T12:00:00", "2026-12-21T00:00:00", CommonGridMode.INTERSECTION, 0.05,
                List.of(TimeFrame.WK), Stock.TTE, Stock.HSBA, Stock.AAPL);

        assertEquals(List.of("2026-12-11T00:00Z", "2026-12-18T00:00Z"), dates(context, Stock.TTE, TimeFrame.WK));
        assertArrayEquals(new double[]{76.13, 76.57}, closes(context, Stock.TTE, TimeFrame.WK), DELTA);
        assertArrayEquals(new double[]{1218.40, 1192.00}, closes(context, Stock.HSBA, TimeFrame.WK), DELTA);
        assertArrayEquals(new double[]{338.65, 337.76}, closes(context, Stock.AAPL, TimeFrame.WK), DELTA);
    }

    // Jeudi 17/12 à 14 h 40, en séance : ni le jeudi, ni la semaine, ni l'heure de 14 h ne sont clôturés.
    @Test
    @DisplayName("Avec WK, D et HR mélangés, chaque unité de temps finit à sa dernière bougie clôturée")
    void shouldEndWithLastClosedCandle() throws DataContextException {
        FullDataContext context = load("2026-11-29T12:00:00", "2026-12-17T14:40:00", CommonGridMode.INTERSECTION, 0.05,
                List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR), Stock.TTE, Stock.HSBA);

        assertEquals("2026-12-11T00:00Z", dates(context, Stock.HSBA, TimeFrame.WK).getLast());
        assertEquals("2026-12-16T00:00Z", dates(context, Stock.HSBA, TimeFrame.D).getLast());
        assertEquals("2026-12-17T13:00Z", dates(context, Stock.HSBA, TimeFrame.HR).getLast());
        assertEquals(76.13, context.getCandleTimeSerie(Stock.TTE, TimeFrame.WK).getLast().close(), DELTA);
        assertEquals(73.80, context.getCandleTimeSerie(Stock.TTE, TimeFrame.D).getLast().close(), DELTA);
        assertEquals(1218.40, context.getCandleTimeSerie(Stock.HSBA, TimeFrame.WK).getLast().close(), DELTA);
        assertEquals(1154.60, context.getCandleTimeSerie(Stock.HSBA, TimeFrame.D).getLast().close(), DELTA);
    }

    // Nuit du 24 au 25/10/2026 : Paris et Londres ouvrent à 7 h UTC le vendredi, à 8 h UTC le lundi.
    @Test
    @DisplayName("En HR, Paris et Londres suivent le changement d'heure européen")
    void shouldFollowEuropeanClockChange() throws DataContextException {
        FullDataContext context = load("2026-10-23T00:00:00", "2026-10-26T20:00:00", CommonGridMode.INTERSECTION, 0.05,
                List.of(TimeFrame.HR), Stock.TTE, Stock.HSBA);

        List<String> expected = List.of(
                "2026-10-23T07:00Z", "2026-10-23T08:00Z", "2026-10-23T09:00Z", "2026-10-23T10:00Z", "2026-10-23T11:00Z",
                "2026-10-23T12:00Z", "2026-10-23T13:00Z", "2026-10-23T14:00Z", "2026-10-23T15:00Z",
                "2026-10-26T08:00Z", "2026-10-26T09:00Z", "2026-10-26T10:00Z", "2026-10-26T11:00Z", "2026-10-26T12:00Z",
                "2026-10-26T13:00Z", "2026-10-26T14:00Z", "2026-10-26T15:00Z", "2026-10-26T16:00Z");
        assertEquals(expected, dates(context, Stock.TTE, TimeFrame.HR));
        assertEquals(expected, dates(context, Stock.HSBA, TimeFrame.HR));
    }

    // Une semaine après l'Europe : New York ouvre à 13 h 30 UTC le vendredi 30/10, à 14 h 30 UTC le lundi 02/11.
    @Test
    @DisplayName("En HR, New York suit le changement d'heure américain")
    void shouldFollowAmericanClockChange() throws DataContextException {
        FullDataContext context = load("2026-10-30T00:00:00", "2026-11-02T22:00:00", CommonGridMode.INTERSECTION, 0.05,
                List.of(TimeFrame.HR), Stock.AAPL);

        assertEquals(List.of(
                "2026-10-30T13:30Z", "2026-10-30T14:30Z", "2026-10-30T15:30Z", "2026-10-30T16:30Z", "2026-10-30T17:30Z", "2026-10-30T18:30Z", "2026-10-30T19:30Z",
                "2026-11-02T14:30Z", "2026-11-02T15:30Z", "2026-11-02T16:30Z", "2026-11-02T17:30Z", "2026-11-02T18:30Z", "2026-11-02T19:30Z", "2026-11-02T20:30Z"),
                dates(context, Stock.AAPL, TimeFrame.HR));
    }

    @Test
    @DisplayName("En D, les deux changements d'heure ne décalent et ne perdent aucun jour")
    void shouldKeepDaysAcrossClockChanges() throws DataContextException {
        FullDataContext context = load("2026-10-22T12:00:00", "2026-11-04T00:00:00", CommonGridMode.INTERSECTION, 0.05,
                List.of(TimeFrame.D), Stock.TTE, Stock.HSBA, Stock.AAPL);

        assertEquals(List.of("2026-10-23T00:00Z", "2026-10-26T00:00Z", "2026-10-27T00:00Z", "2026-10-28T00:00Z", "2026-10-29T00:00Z",
                "2026-10-30T00:00Z", "2026-11-02T00:00Z", "2026-11-03T00:00Z"), dates(context, Stock.AAPL, TimeFrame.D));
    }

    // Le lundi 31/08/2026 est férié à Londres seulement : 1 date sur 15 à compléter, soit 6,7 %.
    @Test
    @DisplayName("En union, un férié à Londres est refusé avec un seuil de 5 %")
    void shouldRefuseLondonHolidayAtFivePercent() {
        DataContextException error = assertThrows(DataContextException.class, () -> load("2026-08-16T12:00:00", "2026-09-05T00:00:00",
                CommonGridMode.UNION, 0.05, List.of(TimeFrame.D), Stock.TTE, Stock.HSBA, Stock.AAPL));

        assertTrue(error.getMessage().contains("HSBA.L D: 1 of 15 dates missing"), error.getMessage());
    }

    // Index 9, 10 et 11 : vendredi 28/08, lundi 31/08 (férié à Londres) et mardi 01/09.
    @Test
    @DisplayName("En union, avec un seuil de 10 %, le férié à Londres reprend la clôture du vendredi")
    void shouldFillLondonHolidayAtTenPercent() throws DataContextException {
        FullDataContext context = load("2026-08-16T12:00:00", "2026-09-05T00:00:00", CommonGridMode.UNION, 0.10,
                List.of(TimeFrame.D), Stock.TTE, Stock.HSBA, Stock.AAPL);

        assertEquals(15, context.getSize(TimeFrame.D));
        assertEquals("2026-08-31T00:00Z", dates(context, Stock.HSBA, TimeFrame.D).get(10));
        assertEquals(closes(context, Stock.HSBA, TimeFrame.D)[9], closes(context, Stock.HSBA, TimeFrame.D)[10]);
    }

    @Test
    @DisplayName("En intersection, le férié à Londres disparaît des dates et rien n'est à compléter")
    void shouldSkipLondonHolidayInIntersection() throws DataContextException {
        FullDataContext context = load("2026-08-26T12:00:00", "2026-09-03T00:00:00", CommonGridMode.INTERSECTION, 0.0,
                List.of(TimeFrame.D), Stock.TTE, Stock.HSBA, Stock.AAPL);

        assertEquals(List.of("2026-08-27T00:00Z", "2026-08-28T00:00Z", "2026-09-01T00:00Z", "2026-09-02T00:00Z"),
                dates(context, Stock.TTE, TimeFrame.D));
    }

    // Les heures commencent à 0 minute à Paris, à 30 minutes à New York.
    @Test
    @DisplayName("En HR, Paris et New York n'ont aucune date commune : le contexte est refusé")
    void shouldRefuseParisAndNewYorkHours() {
        assertThrows(DataContextException.class, () -> load("2026-12-14T00:00:00", "2026-12-18T22:00:00",
                CommonGridMode.INTERSECTION, 0.05, List.of(TimeFrame.HR), Stock.TTE, Stock.AAPL));
    }

    // Paris (9 h à 17 h 30) et Londres (8 h à 16 h 30) sont ouverts aux mêmes instants : aucune heure à compléter.
    @Test
    @DisplayName("En HR et en union, Paris et Londres ont les mêmes 9 bougies sur une journée")
    void shouldAddNoHourBetweenParisAndLondon() throws DataContextException {
        FullDataContext context = load("2026-12-17T00:00:00", "2026-12-17T22:00:00", CommonGridMode.UNION, 0.0,
                List.of(TimeFrame.HR), Stock.TTE, Stock.HSBA);

        List<String> expected = List.of(
                "2026-12-17T08:00Z", "2026-12-17T09:00Z", "2026-12-17T10:00Z", "2026-12-17T11:00Z", "2026-12-17T12:00Z",
                "2026-12-17T13:00Z", "2026-12-17T14:00Z", "2026-12-17T15:00Z", "2026-12-17T16:00Z");
        assertEquals(expected, dates(context, Stock.TTE, TimeFrame.HR));
        assertEquals(expected, dates(context, Stock.HSBA, TimeFrame.HR));
    }

    // L'union commence à l'ouverture de New York : ses 7 heures (14 h 30 à 20 h 30) et les 2 dernières de Paris (15 h et 16 h).
    @Test
    @DisplayName("En HR et en union, Paris et New York sont refusés même avec un seuil de 10 %")
    void shouldRefuseParisAndNewYorkHoursInUnion() {
        DataContextException error = assertThrows(DataContextException.class, () -> load("2026-12-17T00:00:00", "2026-12-17T22:00:00",
                CommonGridMode.UNION, 0.10, List.of(TimeFrame.HR), Stock.TTE, Stock.AAPL));

        assertTrue(error.getMessage().contains("TTE.PA HR: 7 of 9 dates missing"), error.getMessage());
        assertTrue(error.getMessage().contains("AAPL HR: 2 of 9 dates missing"), error.getMessage());
    }

    private FullDataContext load(String start, String end, CommonGridMode mode, double maxCompletedShare, List<TimeFrame> timeFrames,
                                 Instrument... instruments) throws DataContextException {
        CsvInstrumentDataBase csv = new CsvInstrumentDataBase(csvDirectory);
        return new FullDataContext(
                TimeTools.fromDateTimeStringToLong(start, ZoneIdEnum.UTC),
                TimeTools.fromDateTimeStringToLong(end, ZoneIdEnum.UTC),
                new LastObservationCarriedForwardStrategy(Duration.ofDays(5).toSeconds(), 0.0),
                List.of(csv, new YahooFinanceLoader(csv, csv)),
                List.of(instruments), timeFrames, mode, maxCompletedShare);
    }

    private static List<String> dates(FullDataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size())
                .mapToObj(i -> TimeTools.fromLongToZonedDateTime(serie.getTimestamp(i), ZoneOffset.UTC).toString())
                .toList();
    }

    private static double[] closes(FullDataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size()).mapToDouble(i -> serie.getCandle(i).close()).toArray();
    }
}
