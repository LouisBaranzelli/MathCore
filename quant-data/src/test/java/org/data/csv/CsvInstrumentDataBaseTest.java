package org.data.csv;

import org.fin.loading.LoadingException;
import org.fin.instruments.Indicator;
import org.fin.instruments.Stock;
import org.fin.candles.Candle;
import org.fin.calendar.AlignerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.timeserie.TimeFrame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Gestionnaire de base de données CSV pour Instruments")
class CsvInstrumentDataBaseTest {

    @TempDir
    Path tempDir;

    private CsvInstrumentDataBase csvDataBase;
    private final ZoneIdEnum zoneId = ZoneIdEnum.EUROPE_PARIS;

    @BeforeEach
    void setUp() {
        csvDataBase = new CsvInstrumentDataBase(tempDir);
    }

    @Nested
    @DisplayName("Tests de Chargement et Sauvegarde de Base")
    class BasicOperationsTest {

        @Test
        @DisplayName("Devrait lever LoadingException si le fichier/données n'existent pas")
        void shouldThrowException_whenLoadingNonExistentData() {
            assertThrows(LoadingException.class, () ->
                    csvDataBase.load(0, 4000, Stock.SU, TimeFrame.D, date -> true)
            );
        }

        @Test
        @DisplayName("Devrait sauvegarder et recharger les bougies nominalement")
        void shouldSaveAndLoadCandlesCorrectly() throws LoadingException {
            long start = TimeTools.fromDateTimeStringToLong("2020-01-01T00:00:00", zoneId);
            long lastDate = TimeTools.fromDateTimeStringToLong("2020-01-06T00:00:00", zoneId);

            Candle firstCandle = Candle.randomCandle(start);
            List<Candle> candlesToSave = List.of(
                    firstCandle,
                    Candle.randomCandle(TimeTools.fromDateTimeStringToLong("2020-01-02T00:00:00", zoneId)),
                    Candle.randomCandle(TimeTools.fromDateTimeStringToLong("2020-01-03T00:00:00", zoneId)),
                    Candle.randomCandle(TimeTools.fromDateTimeStringToLong("2020-01-04T00:00:00", zoneId)),
                    Candle.randomCandle(TimeTools.fromDateTimeStringToLong("2020-01-05T00:00:00", zoneId)),
                    Candle.randomCandle(lastDate)
            );

            csvDataBase.save(Stock.SU, TimeFrame.D, candlesToSave);

            List<Candle> loadedCandles = csvDataBase.load(start, lastDate, Stock.SU, TimeFrame.D, date -> true);

            assertEquals(6, loadedCandles.size());
            assertEquals(firstCandle, loadedCandles.get(0));
        }

        @Test
        @DisplayName("Devrait ignorer les bougies doublons lors de la resauvegarde")
        void shouldDeduplicateCandles_whenSavingDuplicateTimeFrames() throws LoadingException {
            long start = TimeTools.fromDateTimeStringToLong("2020-01-01T00:00:00", zoneId);
            long date1 = TimeTools.fromDateTimeStringToLong("2020-01-02T00:00:00", zoneId);

            Candle candle1 = Candle.randomCandle(start);
            Candle candle2 = Candle.randomCandle(date1);

            csvDataBase.save(Stock.SU, TimeFrame.D, List.of(candle1, candle2));
            // Tentative de sauvegarde avec un doublon de candle2
            csvDataBase.save(Stock.SU, TimeFrame.D, List.of(candle1, candle2, candle2));

            List<Candle> loadedCandles = csvDataBase.load(start, date1, Stock.SU, TimeFrame.D, date -> true);

            assertEquals(2, loadedCandles.size());
        }
    }

    @Nested
    @DisplayName("Tests d'Isolation des Données et Validation")
    class IsolationAndValidationTest {

        @Test
        @DisplayName("Devrait isoler les données par TimeFrame sur le même stock")
        void shouldIsolateDataByTimeFrame() throws LoadingException {
            long start = TimeTools.fromDateTimeStringToLong("2020-01-01T00:00:00", zoneId);
            long endMi5 = TimeTools.fromDateTimeStringToLong("2020-01-01T00:05:00", zoneId);

            Candle c1 = Candle.randomCandle(start);
            Candle c2 = Candle.randomCandle(endMi5);

            csvDataBase.save(Stock.SU, TimeFrame.MI5, List.of(c1, c2));

            List<Candle> loadedMi5 = csvDataBase.load(start, endMi5, Stock.SU, TimeFrame.MI5, date -> true);
            assertEquals(2, loadedMi5.size());

            // Vérifie que le TimeFrame Daily sur le même stock n'est pas pollué
            assertThrows(LoadingException.class, () ->
                    csvDataBase.load(start, endMi5, Stock.SU, TimeFrame.D, date -> true)
            );
        }

        @Test
        @DisplayName("Devrait isoler les données par Instrument")
        void shouldIsolateDataByInstrument() throws LoadingException {
            long start = TimeTools.fromDateTimeStringToLong("2020-01-01T00:00:00", zoneId);
            long end = TimeTools.fromDateTimeStringToLong("2020-01-02T00:00:00", zoneId);

            csvDataBase.save(Stock.SU, TimeFrame.D, List.of(Candle.randomCandle(start)));

            assertThrows(LoadingException.class, () ->
                    csvDataBase.load(start, end, Stock.TTE, TimeFrame.D, date -> true)
            );
        }

        @Test
        @DisplayName("Devrait échouer lors du chargement si le trou de données dépasse le seuil autorisé")
        void shouldThrowException_whenDataCompletenessUnderThreshold() throws LoadingException {
            long start = TimeTools.fromDateTimeStringToLong("2020-01-01T00:00:00", zoneId);
            long endWithGap = TimeTools.fromDateTimeStringToLong("2020-01-09T00:00:00", zoneId);

            // Données éparses créant un trou important entre le 01 et le 09 janvier
            List<Candle> gappedCandles = List.of(
                    Candle.randomCandle(start),
                    Candle.randomCandle(endWithGap)
            );

            csvDataBase.save(Stock.SU, TimeFrame.D, gappedCandles);

            assertThrows(LoadingException.class, () ->
                    csvDataBase.load(start, endWithGap, Stock.SU, TimeFrame.D, date -> true)
            );
        }
    }

    @Test
    @DisplayName("Devrait convertir la résolution lors du passage de Daily à Weekly")
    void shouldSwitchFromDaysToWeeks() throws LoadingException {
        ZoneIdEnum parisZone = ZoneIdEnum.EUROPE_PARIS;
        long day1 = TimeTools.fromDayStringToLong("2026-08-07", parisZone);

        Candle candle1 = Candle.randomCandle(day1);
        csvDataBase.save(Stock.TTE, TimeFrame.D, List.of(candle1));

        List<Candle> loadedWeekly = csvDataBase.load(day1, day1, Stock.TTE, TimeFrame.WK, AlignerService.getValidDatePredicateBasedOnAligner(Stock.TTE, TimeFrame.WK));
        assertEquals(1, loadedWeekly.size());

        List<Candle> fullWeekCandles = List.of(
                candle1,
                Candle.randomCandle(TimeTools.fromDayStringToLong("2026-08-10", parisZone)),
                Candle.randomCandle(TimeTools.fromDayStringToLong("2026-08-11", parisZone)),
                Candle.randomCandle(TimeTools.fromDayStringToLong("2026-08-12", parisZone)),
                Candle.randomCandle(TimeTools.fromDayStringToLong("2026-08-13", parisZone)),
                Candle.randomCandle(TimeTools.fromDayStringToLong("2026-08-14", parisZone))
        );

        csvDataBase.save(Stock.TTE, TimeFrame.D, fullWeekCandles);

        long endWeek = TimeTools.fromDayStringToLong("2026-08-14", parisZone);
        List<Candle> reloadedWeekly = csvDataBase.load(day1, endWeek, Stock.TTE, TimeFrame.WK, AlignerService.getValidDatePredicateBasedOnAligner(Stock.TTE, TimeFrame.WK));

        assertEquals(2, reloadedWeekly.size());
    }

    // Vendredi 25/12/2026 férié : la dernière bougie journalière de la semaine est celle du jeudi 24.
    @Test
    @DisplayName("Une semaine finissant un vendredi férié est datée du vendredi, avec la clôture du jeudi")
    void shouldDateWeekOnFridayHoliday() throws LoadingException {
        long previousFriday = TimeTools.fromDayStringToLong("2026-12-18", zoneId);
        long christmas = TimeTools.fromDayStringToLong("2026-12-25", zoneId);
        csvDataBase.save(Stock.TTE, TimeFrame.D, List.of(
                flatCandle("2026-12-18", 18), flatCandle("2026-12-21", 21), flatCandle("2026-12-22", 22),
                flatCandle("2026-12-23", 23), flatCandle("2026-12-24", 24)));

        List<Candle> weekly = csvDataBase.load(previousFriday, christmas, Stock.TTE, TimeFrame.WK);

        assertEquals(List.of(previousFriday, christmas), weekly.stream().map(Candle::timestamp).toList());
        assertEquals(List.of(18.0, 24.0), weekly.stream().map(Candle::close).toList());
    }

    // Vendredi saint 03/04/2026 : New York est fermé, la semaine se termine avec la bougie du jeudi 2.
    @Test
    @DisplayName("Une semaine américaine finissant le Vendredi saint se construit avec la clôture du jeudi")
    void shouldBuildUsWeekEndingOnGoodFriday() throws LoadingException {
        ZoneIdEnum newYork = ZoneIdEnum.AMERICA_NEW_YORK;
        long goodFriday = TimeTools.fromDayStringToLong("2026-04-03", newYork);
        csvDataBase.save(Stock.AAPL, TimeFrame.D, List.of("2026-03-30", "2026-03-31", "2026-04-01", "2026-04-02").stream()
                .map(day -> Candle.ofAny(Stock.AAPL, TimeTools.fromDayStringToLong(day, newYork), 1, 1, 1, 1, 0))
                .toList());

        List<Candle> weekly = csvDataBase.load(goodFriday, goodFriday, Stock.AAPL, TimeFrame.WK);

        assertEquals(List.of(goodFriday), weekly.stream().map(Candle::timestamp).toList());
    }

    // Données arrêtées au mercredi : son prix ne doit pas passer pour la clôture de la semaine.
    @Test
    @DisplayName("Une semaine sans la bougie de son dernier jour ouvré n'est pas fabriquée")
    void shouldNotBuildIncompleteWeek() {
        csvDataBase.save(Stock.TTE, TimeFrame.D, List.of(flatCandle("2026-12-18", 18), flatCandle("2026-12-23", 23)));

        assertThrows(LoadingException.class, () -> csvDataBase.load(TimeTools.fromDayStringToLong("2026-12-18", zoneId),
                TimeTools.fromDayStringToLong("2026-12-25", zoneId), Stock.TTE, TimeFrame.WK));
    }

    // Semaine du 9 au 13/02/2026 : ouverture du lundi, clôture du vendredi, extrêmes au milieu de la semaine.
    @Test
    @DisplayName("Sans fichier hebdomadaire, la semaine est construite avec toutes ses bougies journalières")
    void shouldBuildWeekFromAllDays() throws LoadingException {
        csvDataBase.save(Stock.TTE, TimeFrame.D, List.of(
                candle("2026-02-09", 10, 12, 9, 11, 100), candle("2026-02-10", 11, 20, 10, 12, 200),
                candle("2026-02-11", 12, 13, 5, 12, 300), candle("2026-02-12", 12, 14, 11, 13, 400),
                candle("2026-02-13", 13, 15, 12, 14, 500)));
        long friday = TimeTools.fromDayStringToLong("2026-02-13", zoneId);

        List<Candle> weekly = csvDataBase.load(friday, friday, Stock.TTE, TimeFrame.WK);

        assertEquals(1, weekly.size());
        assertCandle(candle("2026-02-13", 10, 20, 5, 14, 1500), weekly.getFirst());
    }

    @Test
    @DisplayName("Sauvegarder une semaine ne modifie pas la bougie journalière du vendredi, et inversement")
    void shouldKeepWeeklyAndDailyApart() throws LoadingException {
        Candle day = candle("2026-02-13", 13, 15, 12, 14, 500);
        Candle week = candle("2026-02-13", 10, 20, 5, 14, 1500);
        csvDataBase.save(Stock.TTE, TimeFrame.D, List.of(day));
        csvDataBase.save(Stock.TTE, TimeFrame.WK, List.of(week));

        assertCandle(day, csvDataBase.load(day.timestamp(), day.timestamp(), Stock.TTE, TimeFrame.D).getFirst());
        assertCandle(week, csvDataBase.load(day.timestamp(), day.timestamp(), Stock.TTE, TimeFrame.WK).getFirst());
    }

    // Le fichier hebdomadaire s'arrête au 13/02, les bougies journalières vont jusqu'au 20/02.
    @Test
    @DisplayName("Un fichier hebdomadaire trop court laisse la place aux bougies journalières")
    void shouldUseDailyCandlesWhenWeeklyFileIsTooShort() throws LoadingException {
        csvDataBase.save(Stock.TTE, TimeFrame.WK, List.of(flatCandle("2026-02-13", 1)));
        csvDataBase.save(Stock.TTE, TimeFrame.D, List.of(flatCandle("2026-02-13", 13), flatCandle("2026-02-20", 20)));

        List<Candle> weekly = csvDataBase.load(TimeTools.fromDayStringToLong("2026-02-13", zoneId),
                TimeTools.fromDayStringToLong("2026-02-20", zoneId), Stock.TTE, TimeFrame.WK);

        assertEquals(List.of(13.0, 20.0), weekly.stream().map(Candle::close).toList());
    }

    // Fausse bougie du 25/12, laissée dans les anciens fichiers par une sauvegarde hebdomadaire.
    @Test
    @DisplayName("Une bougie journalière datée d'un jour férié n'entre pas dans la semaine")
    void shouldIgnoreCandleOnHoliday() throws LoadingException {
        long christmas = TimeTools.fromDayStringToLong("2026-12-25", zoneId);
        csvDataBase.save(Stock.TTE, TimeFrame.D, List.of(flatCandle("2026-12-24", 24), candle("2026-12-25", 1, 99, 1, 50, 5000)));

        assertCandle(flatCandle("2026-12-25", 24), csvDataBase.load(christmas, christmas, Stock.TTE, TimeFrame.WK).getFirst());
    }

    // ASML est cotée à Amsterdam et à New York sous le même nom : un fichier commun mélangerait les deux cours.
    @Test
    @DisplayName("Deux cotations d'une même société dans deux pays ont chacune leur fichier")
    void shouldSeparateListingsByCountry() throws LoadingException {
        Candle amsterdam = flatCandle("2026-02-13", 180);
        Candle newYork = flatCandle("2026-02-13", 181);
        csvDataBase.save(Stock.ASML_NL, TimeFrame.D, List.of(amsterdam));
        csvDataBase.save(Stock.ASML, TimeFrame.D, List.of(newYork));

        assertCandle(amsterdam, csvDataBase.loadAll(Stock.ASML_NL, TimeFrame.D).getFirst());
        assertCandle(newYork, csvDataBase.loadAll(Stock.ASML, TimeFrame.D).getFirst());
    }

    @ParameterizedTest
    @CsvSource({"D, Airbus_FR 1 Day.csv", "WK, Airbus_FR 1 Week.csv", "HR, Airbus_FR 1 Hour.csv"})
    @DisplayName("Le fichier porte le nom de l'action, son pays et la période")
    void shouldNameFileAfterLabelAndCountry(TimeFrame timeFrame, String fileName) {
        csvDataBase.save(Stock.AIR, timeFrame, List.of(flatCandle("2026-02-13", 180)));

        assertTrue(Files.exists(tempDir.resolve(fileName)));
    }

    @Test
    @DisplayName("Un instrument sans pays garde son seul nom")
    void shouldNameFileAfterLabelWithoutCountry() {
        csvDataBase.save(Indicator.VIX, TimeFrame.D, List.of(flatCandle("2026-02-13", 18)));

        assertTrue(Files.exists(tempDir.resolve("CBOE Volatility Index 1 Day.csv")));
    }

    private static void assertCandle(Candle expected, Candle actual) {
        assertAll(
                () -> assertEquals(expected.timestamp(), actual.timestamp()),
                () -> assertEquals(expected.open(), actual.open()),
                () -> assertEquals(expected.high(), actual.high()),
                () -> assertEquals(expected.low(), actual.low()),
                () -> assertEquals(expected.close(), actual.close()),
                () -> assertEquals(expected.volume(), actual.volume()));
    }

    private Candle candle(String day, double open, double high, double low, double close, double volume) {
        return Candle.ofPrice(Stock.TTE, TimeTools.fromDayStringToLong(day, zoneId), open, high, low, close, volume);
    }

    private Candle flatCandle(String day, double price) {
        return Candle.ofPrice(Stock.TTE, TimeTools.fromDayStringToLong(day, zoneId), price, price, price, price, 1.0);
    }


}