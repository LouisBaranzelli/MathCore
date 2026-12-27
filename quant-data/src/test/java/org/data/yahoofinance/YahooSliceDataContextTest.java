package org.data.yahoofinance;

import org.data.csv.CsvInstrumentDataBase;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.DataContext;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.context.SliceDataContext;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tranches de deux contextes chargés une seule fois par le vrai Yahoo, comparées à des valeurs écrites en dur. Heures en UTC.
 * <p>
 * Clôtures relevées sur investing.com. Yahoo ne garde les heures que 730 jours : tests HR valables jusqu'en octobre 2028.
 */
@DisplayName("SliceDataContext sur un contexte chargé par Yahoo")
class YahooSliceDataContextTest {

    private static final double DELTA = 0.02;

    @TempDir
    static Path csvDirectory;

    /** Paris, Londres et New York en D et WK, du 7 au 20 décembre 2026. */
    private static FullDataContext december;
    /** Paris et Londres en HR, autour du changement d'heure européen du 25 octobre 2026. */
    private static FullDataContext october;

    @BeforeAll
    static void loadOnce() throws DataContextException {
        december = load("2026-12-06T12:00:00", "2026-12-21T00:00:00", List.of(TimeFrame.D, TimeFrame.WK), Stock.TTE, Stock.HSBA, Stock.AAPL);
        october = load("2026-10-22T00:00:00", "2026-10-27T20:00:00", List.of(TimeFrame.HR), Stock.TTE, Stock.HSBA);
    }

    // Un jour n'est connu qu'à minuit UTC : le mercredi 16 apparaît le jeudi 17 à 0 h.
    @ParameterizedTest(name = "au {0} : {1}")
    @CsvSource({
            "2026-12-16T14:00:00, 2026-12-15T00:00Z, 73.91, 1180.20, 327.68",
            "2026-12-16T23:59:59, 2026-12-15T00:00Z, 73.91, 1180.20, 327.68",
            "2026-12-17T00:00:00, 2026-12-16T00:00Z, 73.80, 1154.60, 326.57",
            "2026-12-18T23:59:59, 2026-12-17T00:00Z, 75.31, 1175.80, 328.73",
            "2026-12-19T00:00:00, 2026-12-18T00:00Z, 76.57, 1192.00, 337.76",
            "2026-12-20T12:00:00, 2026-12-18T00:00Z, 76.57, 1192.00, 337.76"
    })
    @DisplayName("En D, les trois pays finissent au dernier jour clôturé, à la bonne clôture")
    void shouldEndWithLastClosedDay(String end, String lastDate, double totalEnergies, double hsbc, double apple) {
        DataContext slice = slice("2026-12-07T12:00:00", end, december);

        assertLast(lastDate, totalEnergies, slice, Stock.TTE, TimeFrame.D);
        assertLast(lastDate, hsbc, slice, Stock.HSBA, TimeFrame.D);
        assertLast(lastDate, apple, slice, Stock.AAPL, TimeFrame.D);
    }

    // Une semaine n'est connue que le lundi à 0 h UTC.
    @ParameterizedTest(name = "au {0} : {1}")
    @CsvSource({
            "2026-12-18T22:00:00, 2026-12-11T00:00Z, 76.13, 1218.40, 338.65",
            "2026-12-20T23:59:59, 2026-12-11T00:00Z, 76.13, 1218.40, 338.65",
            "2026-12-21T00:00:00, 2026-12-18T00:00Z, 76.57, 1192.00, 337.76"
    })
    @DisplayName("En WK, les trois pays finissent à la dernière semaine clôturée, à la bonne clôture")
    void shouldEndWithLastClosedWeek(String end, String lastDate, double totalEnergies, double hsbc, double apple) {
        DataContext slice = slice("2026-12-07T12:00:00", end, december);

        assertLast(lastDate, totalEnergies, slice, Stock.TTE, TimeFrame.WK);
        assertLast(lastDate, hsbc, slice, Stock.HSBA, TimeFrame.WK);
        assertLast(lastDate, apple, slice, Stock.AAPL, TimeFrame.WK);
    }

    @ParameterizedTest(name = "au {0} : {1}")
    @CsvSource({
            "2026-10-23T12:59:59, 2026-10-23T11:00Z",
            "2026-10-23T13:00:00, 2026-10-23T12:00Z",
            "2026-10-25T12:00:00, 2026-10-23T15:00Z", // dimanche du changement d'heure : vendredi, 17 h à Paris
            "2026-10-26T08:59:59, 2026-10-23T15:00Z", // lundi : la première heure n'est pas finie
            "2026-10-26T09:00:00, 2026-10-26T08:00Z",
            "2026-10-26T18:00:00, 2026-10-26T16:00Z"
    })
    @DisplayName("En HR, Paris et Londres finissent à la dernière heure clôturée, avant et après le changement d'heure")
    void shouldEndWithLastClosedHour(String end, String lastDate) {
        DataContext slice = slice("2026-10-22T12:00:00", end, october);

        assertEquals(lastDate, date(slice.getCandleTimeSerie(Stock.TTE, TimeFrame.HR).getLast().timestamp()));
        assertEquals(lastDate, date(slice.getCandleTimeSerie(Stock.HSBA, TimeFrame.HR).getLast().timestamp()));
    }

    @Test
    @DisplayName("Une tranche commence au jour demandé, à la bonne clôture")
    void shouldStartOnRequestedDay() {
        CandleTimeSerie serie = slice("2026-12-14T12:00:00", "2026-12-18T00:00:00", december).getCandleTimeSerie(Stock.HSBA, TimeFrame.D);

        assertEquals(4, serie.size());
        assertEquals("2026-12-14T00:00Z", date(serie.getFirst().timestamp()));
        assertEquals(1215.20, serie.getFirst().close(), DELTA);
    }

    private static void assertLast(String expectedDate, double expectedClose, DataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        assertEquals(expectedDate, date(serie.getLast().timestamp()));
        assertEquals(expectedClose, serie.getLast().close(), DELTA);
    }

    private static FullDataContext load(String start, String end, List<TimeFrame> timeFrames, Instrument... instruments) throws DataContextException {
        CsvInstrumentDataBase csv = new CsvInstrumentDataBase(csvDirectory);
        return new FullDataContext(utc(start), utc(end), new LastObservationCarriedForwardStrategy(Duration.ofDays(5).toSeconds(), 0.0),
                List.of(csv, new YahooFinanceLoader(csv, csv)), List.of(instruments), timeFrames);
    }

    private static DataContext slice(String start, String end, DataContext source) {
        return new SliceDataContext(utc(start), utc(end), source);
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }

    private static String date(long timestamp) {
        return TimeTools.fromLongToZonedDateTime(timestamp, ZoneIdEnum.UTC.getZoneId()).toString().replace("[UTC]", "");
    }
}
