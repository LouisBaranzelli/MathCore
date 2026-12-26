package org.data.yahoofinance;

import org.data.csv.CsvInstrumentDataBase;
import org.fin.candles.Candle;
import org.fin.instruments.Stock;
import org.fin.loading.LoadingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Une bougie en cours a un prix provisoire : elle ne doit jamais arriver dans le CSV. Aucun appel à Yahoo ici. */
@DisplayName("Seules les bougies terminées sont enregistrées")
class YahooFinanceClosedCandlesTest {

    private static final ZoneIdEnum PARIS = ZoneIdEnum.EUROPE_PARIS;

    @TempDir
    Path tempDir;

    private CsvInstrumentDataBase csv;

    @BeforeEach
    void setUp() {
        csv = new CsvInstrumentDataBase(tempDir);
    }

    // Le 29/03/2026 (passage à l'heure d'été) dure 23 h : la fin de journée reste minuit, heure locale.
    @ParameterizedTest(name = "{0} du {1}, à {2} heure locale ({3}) : terminée = {4}")
    @CsvSource({
            "D,    2026-03-10T00:00:00, 2026-03-10T14:00:00, EUROPE_PARIS,     false",
            "D,    2026-03-10T00:00:00, 2026-03-10T23:59:59, EUROPE_PARIS,     false",
            "D,    2026-03-10T00:00:00, 2026-03-11T00:00:00, EUROPE_PARIS,     true",
            "D,    2026-03-29T00:00:00, 2026-03-29T23:59:59, EUROPE_PARIS,     false",
            "D,    2026-03-29T00:00:00, 2026-03-30T00:00:00, EUROPE_PARIS,     true",
            "D,    2026-03-10T00:00:00, 2026-03-10T23:59:59, AMERICA_NEW_YORK, false",
            "D,    2026-03-10T00:00:00, 2026-03-11T00:00:00, AMERICA_NEW_YORK, true",
            "WK,   2026-03-13T00:00:00, 2026-03-11T14:00:00, EUROPE_PARIS,     false",
            "WK,   2026-03-13T00:00:00, 2026-03-13T23:59:59, EUROPE_PARIS,     false",
            "WK,   2026-03-13T00:00:00, 2026-03-14T00:00:00, EUROPE_PARIS,     true",
            "HR,   2026-03-10T14:00:00, 2026-03-10T14:59:59, EUROPE_PARIS,     false",
            "HR,   2026-03-10T14:00:00, 2026-03-10T15:00:00, EUROPE_PARIS,     true",
            "MI5,  2026-03-10T14:00:00, 2026-03-10T14:04:59, EUROPE_PARIS,     false",
            "MI5,  2026-03-10T14:00:00, 2026-03-10T14:05:00, EUROPE_PARIS,     true"
    })
    @DisplayName("Une bougie est terminée à la fin exacte de sa période")
    void shouldDetectClosedCandle(TimeFrame timeFrame, String candle, String now, ZoneIdEnum zone, boolean expected) {
        assertEquals(expected, YahooFinanceTimeService.isClosed(TimeTools.fromDateTimeStringToLong(candle, zone),
                timeFrame, zone.getZoneId(), TimeTools.fromDateTimeStringToLong(now, zone)));
    }

    // Mardi 10/03 à 14 h : le prix de mardi est provisoire, le CSV s'arrête à lundi.
    @Test
    @DisplayName("Un chargement en séance enregistre jusqu'au jour précédent")
    void shouldSaveUntilPreviousDay() throws LoadingException {
        loaderAt("2026-03-10T14:00:00").onSuccessLoading(Stock.TTE, TimeFrame.D, List.of(candle("2026-03-09", 51), candle("2026-03-10", 52)));

        assertEquals(List.of(51.0), savedCloses());
    }

    @Test
    @DisplayName("Un chargement du lendemain enregistre la vraie clôture")
    void shouldSaveFinalCloseNextDay() throws LoadingException {
        loaderAt("2026-03-10T14:00:00").onSuccessLoading(Stock.TTE, TimeFrame.D, List.of(candle("2026-03-09", 51), candle("2026-03-10", 52)));
        loaderAt("2026-03-11T00:00:00").onSuccessLoading(Stock.TTE, TimeFrame.D, List.of(candle("2026-03-09", 51), candle("2026-03-10", 54)));

        assertEquals(List.of(51.0, 54.0), savedCloses());
    }

    @Test
    @DisplayName("Sans aucune bougie terminée, rien n'est enregistré")
    void shouldSaveNothingWhenAllCandlesAreOpen() throws LoadingException {
        loaderAt("2026-03-10T14:00:00").onSuccessLoading(Stock.TTE, TimeFrame.D, List.of(candle("2026-03-10", 52)));

        assertTrue(savedCloses().isEmpty());
    }

    private YahooFinanceLoader loaderAt(String now) {
        Instant instant = TimeTools.fromLongToInstant(TimeTools.fromDateTimeStringToLong(now, PARIS));
        return new YahooFinanceLoader(Clock.fixed(instant, ZoneOffset.UTC), csv, csv);
    }

    private List<Double> savedCloses() throws LoadingException {
        return csv.loadAll(Stock.TTE, TimeFrame.D).stream().map(Candle::close).toList();
    }

    private static Candle candle(String day, double price) {
        return Candle.ofPrice(Stock.TTE, TimeTools.fromDayStringToLong(day, PARIS), price, price, price, price, 1.0);
    }
}
