package org.data.yahoofinance;

import org.fin.context.CommonGridMode;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.data.yahoofinance.YahooLoading.closes;
import static org.data.yahoofinance.YahooLoading.dates;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FullDataContext} chargé par le vrai Yahoo à Paris, Londres et New York. Les prix sont comparés à ceux lus
 * directement dans la réponse de Yahoo (voir {@link YahooReference}).
 */
@RealYahoo
@DisplayName("Vrai Yahoo, FullDataContext : France, Royaume-Uni, États-Unis")
class YahooFullDataContextTest {

    private static final Instrument PARIS = Stock.TTE;
    private static final Instrument LONDON = Stock.HSBA;
    private static final Instrument NEW_YORK = Stock.AAPL;
    private static final List<Instrument> EUROPE = List.of(PARIS, LONDON);
    private static final List<Instrument> ALL = List.of(PARIS, LONDON, NEW_YORK);

    // Printemps 2026 : les trois pays ont 60 séances communes. L'historique D n'expire pas.
    private static final Instant SPRING_START = Instant.parse("2026-03-01T12:00:00Z");
    private static final Instant SPRING_END = Instant.parse("2026-05-30T00:00:00Z");

    @TempDir
    Path csvDirectory;

    private YahooLoading loading;

    @BeforeEach
    void setUp() {
        loading = new YahooLoading(csvDirectory);
    }

    @Nested
    @DisplayName("À cheval sur un changement d'heure")
    class ClockChange {

        @ParameterizedTest(name = "{0}")
        @MethodSource("org.data.yahoofinance.YahooPeriod#clockChanges")
        @DisplayName("En HR, Paris et Londres ont les mêmes dates et le prix de Yahoo à chacune")
        void shouldLoadHoursAcrossClockChange(YahooPeriod period) throws DataContextException {
            FullDataContext context = loading.load(period.start(), period.end(), List.of(TimeFrame.HR), EUROPE);

            assertEquals(dates(context, PARIS, TimeFrame.HR), dates(context, LONDON, TimeFrame.HR));
            assertMatchesYahoo(context, PARIS, TimeFrame.HR);
            assertMatchesYahoo(context, LONDON, TimeFrame.HR);
        }

        // Une erreur d'heure d'été décalerait la première heure commune d'un côté du changement.
        @ParameterizedTest(name = "{0}")
        @MethodSource("org.data.yahoofinance.YahooPeriod#clockChanges")
        @DisplayName("La première heure commune reste 9 h à Londres, 10 h à Paris, avant et après")
        void shouldKeepLocalOpeningHour(YahooPeriod period) throws DataContextException {
            FullDataContext context = loading.load(period.start(), period.end(), List.of(TimeFrame.HR), EUROPE);

            assertEquals(List.of(LocalTime.of(9, 0)), openingHours(context, LONDON));
            assertEquals(List.of(LocalTime.of(10, 0)), openingHours(context, PARIS));
        }

        // Tous les changements d'heure des 700 derniers jours, en Europe et aux États-Unis, dans un seul contexte.
        @ParameterizedTest
        @EnumSource(value = TimeFrame.class, names = {"D", "WK"})
        @DisplayName("En D et WK, les trois pays gardent le bon jour et le bon prix")
        void shouldLoadDaysAcrossClockChanges(TimeFrame timeFrame) throws DataContextException {
            Instant start = YahooPeriod.clockChanges().map(YahooPeriod::start).min(Instant::compareTo).orElseThrow();
            FullDataContext context = loading.load(start, YahooPeriod.recentWeek().end(), List.of(timeFrame), ALL);

            assertMatchesYahoo(context, PARIS, timeFrame);
            assertMatchesYahoo(context, LONDON, timeFrame);
            assertMatchesYahoo(context, NEW_YORK, timeFrame);
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("org.data.yahoofinance.YahooPeriod#clockChanges")
        @Disabled("À vérifier : la grille HR attend 9 h, 10 h... à New York, Yahoo donne 9 h 30, 10 h 30...")
        @DisplayName("En HR, New York se charge et ouvre à 9 h 30, avant et après")
        void shouldLoadNewYorkHoursAcrossClockChange(YahooPeriod period) throws DataContextException {
            FullDataContext context = loading.load(period.start(), period.end(), List.of(TimeFrame.HR), List.of(NEW_YORK));

            assertEquals(List.of(LocalTime.of(9, 30)), openingHours(context, NEW_YORK));
            assertMatchesYahoo(context, NEW_YORK, TimeFrame.HR);
        }

        /** Heures locales, sans doublon, de la première bougie de chaque jour. */
        private static List<LocalTime> openingHours(FullDataContext context, Instrument instrument) {
            ZoneId zone = instrument.getZoneIdEnum().getZoneId();
            return dates(context, instrument, TimeFrame.HR).stream()
                    .map(date -> date.atZone(zone))
                    .collect(Collectors.toMap(ZonedDateTime::toLocalDate, ZonedDateTime::toLocalTime, (first, second) -> first))
                    .values().stream()
                    .distinct().sorted().toList();
        }
    }

    @Nested
    @DisplayName("Seuil de complétion")
    class Threshold {

        // Du lundi au jeudi 15 h 40 à Londres. L'heure de 17 h à Londres est dans la grille, mais la bourse ferme à 16 h 30.
        // Intersection : cette heure est absente à Paris, donc de la grille. Londres seul : 3 dates sur 33 (9,1 %).
        // Union : 3 sur 36 (8,3 %) à Londres, et autant à Paris, où 17 h à Londres est après la clôture.
        @ParameterizedTest(name = "{0}, {1}, seuil {2} : chargé = {3}")
        @CsvSource({
                "Paris et Londres, INTERSECTION, 0.00, true",
                "Paris et Londres, INTERSECTION, 0.05, true",
                "Paris et Londres, INTERSECTION, 0.10, true",
                "Paris et Londres, UNION,        0.05, false",
                "Paris et Londres, UNION,        0.10, true",
                "Londres,          INTERSECTION, 0.05, false",
                "Londres,          INTERSECTION, 0.10, true"
        })
        @DisplayName("En HR, Londres passe ou échoue selon la grille et le seuil")
        void shouldApplyThresholdToLondonHours(String markets, CommonGridMode mode, double share, boolean loaded) {
            YahooPeriod week = YahooPeriod.recentWeek();
            loading.mode(mode).maxCompletedShare(share);

            assertEquals(loaded, isLoaded(week.start(), week.end(), TimeFrame.HR, markets.equals("Londres") ? List.of(LONDON) : EUROPE));
        }

        // Première date 10 h à New York. La grille y contient ensuite 9 h, bourse fermée : 3 dates sur 18 (17 %).
        @ParameterizedTest(name = "seuil {0} : chargé = {1}")
        @CsvSource({"0.05, false", "0.10, false", "0.20, true"})
        @DisplayName("En MI30, New York et Paris échouent à 5 % et à 10 %")
        void shouldApplyThresholdToNewYorkHalfHours(double share, boolean loaded) {
            loading.maxCompletedShare(share);

            assertEquals(loaded, isLoaded(newYorkStart(), newYorkEnd(), TimeFrame.MI30, List.of(PARIS, NEW_YORK)));
        }

        // Sur 60 séances : 3 manquantes font 5 %, 6 font 10 %.
        @ParameterizedTest(name = "{0} jours retirés sur 60, seuil {1} : chargé = {2}")
        @CsvSource({
                "3, 0.05, true", "4, 0.05, false",
                "4, 0.10, true", "6, 0.10, true", "7, 0.10, false"
        })
        @DisplayName("En D, à trois pays, Londres est refusée juste au-dessus du seuil")
        void shouldApplyThresholdToMissingLondonDays(int removed, double share, boolean loaded) {
            loading.maxCompletedShare(share).without(LONDON, removableDays().limit(removed).toList());

            assertEquals(loaded, isLoaded(SPRING_START, SPRING_END, TimeFrame.D, ALL));
        }

        // Le 01/05 est férié à Paris seulement, le 04/05 à Londres seulement : 64 dates en union.
        @ParameterizedTest(name = "{0}, seuil {1} : chargé = {2}")
        @CsvSource({"INTERSECTION, 0.00, true", "UNION, 0.00, false", "UNION, 0.05, true", "UNION, 0.10, true"})
        @DisplayName("En D, les fériés propres à un pays ne comptent qu'en union")
        void shouldCountLocalHolidaysInUnionOnly(CommonGridMode mode, double share, boolean loaded) {
            loading.mode(mode).maxCompletedShare(share);

            assertEquals(loaded, isLoaded(SPRING_START, SPRING_END, TimeFrame.D, ALL));
        }

        /** Vrai si le contexte se charge, faux s'il est refusé pour dates manquantes. Toute autre erreur (réseau) fait échouer le test. */
        private boolean isLoaded(Instant start, Instant end, TimeFrame timeFrame, List<Instrument> instruments) {
            try {
                loading.load(start, end, List.of(timeFrame), instruments);
                return true;
            } catch (DataContextException e) {
                assertTrue(e.getMessage().contains("dates missing"), e.getMessage());
                return false;
            }
        }
    }

    @Nested
    @DisplayName("Dernière valeur")
    class LastValue {

        // Jeudi 15 h 40 à Londres, 16 h 40 à Paris : ni le jeudi, ni la semaine, ni l'heure en cours ne sont clôturés.
        @ParameterizedTest
        @EnumSource(value = TimeFrame.class, names = {"WK", "D", "HR", "MI30"})
        @DisplayName("Avec les quatre unités de temps ensemble, chacune finit par sa dernière bougie clôturée, au prix de Yahoo")
        void shouldEndWithLastClosedCandle(TimeFrame timeFrame) throws DataContextException {
            YahooPeriod week = YahooPeriod.recentWeek();
            FullDataContext context = loading.load(week.start().minus(Duration.ofDays(21)), week.end(), List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR, TimeFrame.MI30), EUROPE);

            Instant expected = lastClosed(week.lastDay(), timeFrame);
            assertEquals(expected, dates(context, PARIS, timeFrame).getLast());
            assertEquals(expected, dates(context, LONDON, timeFrame).getLast());
            assertEquals(yahooClose(context, PARIS, timeFrame, expected), closes(context, PARIS, timeFrame).getLast());
            assertEquals(yahooClose(context, LONDON, timeFrame, expected), closes(context, LONDON, timeFrame).getLast());
        }

        // Clôture relevée à la main dans YahooFinanceLoaderTest.
        @Test
        @DisplayName("TotalEnergies finit à 74,09 le vendredi 7 août 2026")
        void shouldEndWithKnownPrice() throws DataContextException {
            FullDataContext context = loading.load(Instant.parse("2026-07-19T12:00:00Z"), Instant.parse("2026-08-08T00:00:00Z"), List.of(TimeFrame.D), ALL);

            assertEquals(Instant.parse("2026-08-07T00:00:00Z"), dates(context, PARIS, TimeFrame.D).getLast());
            assertEquals(74.08999, closes(context, PARIS, TimeFrame.D).getLast(), 1e-4);
        }

        @Test
        @DisplayName("Sans sa dernière bougie, Londres est refusée, même avec un seuil de 10 %")
        void shouldRefuseMissingLastCandle() {
            loading.maxCompletedShare(0.10).without(LONDON, List.of(LocalDate.parse("2026-05-29")));

            DataContextException error = assertThrows(DataContextException.class, () -> loading.load(SPRING_START, SPRING_END, List.of(TimeFrame.D), ALL));

            assertTrue(error.getMessage().contains("last candle missing"), error.getMessage());
        }

        @Test
        @Disabled("À vérifier : la grille attend une bougie à 17 h à Londres, où la bourse ferme à 16 h 30")
        @DisplayName("Le soir, Londres se charge en HR jusqu'à sa dernière heure de séance")
        void shouldLoadLondonAfterSession() throws DataContextException {
            YahooPeriod week = YahooPeriod.recentWeek();
            FullDataContext context = loading.load(week.start(), week.lastDay().atTime(22, 0).toInstant(ZoneOffset.UTC), List.of(TimeFrame.HR), List.of(LONDON));

            assertEquals(LocalTime.of(16, 0), dates(context, LONDON, TimeFrame.HR).getLast().atZone(LONDON.getZoneIdEnum().getZoneId()).toLocalTime());
        }
    }

    @Nested
    @DisplayName("Complétion et unités de temps mélangées")
    class Completion {

        @Test
        @DisplayName("Un jour retiré à Londres reprend la veille, sans toucher aux autres pays ni à la semaine")
        void shouldFillRemovedDay() throws DataContextException {
            LocalDate removed = LocalDate.parse("2026-03-11");
            FullDataContext context = loading.without(LONDON, List.of(removed)).load(SPRING_START, SPRING_END, List.of(TimeFrame.D, TimeFrame.WK), ALL);

            int index = dates(context, LONDON, TimeFrame.D).indexOf(removed.atStartOfDay(ZoneOffset.UTC).toInstant());
            assertEquals(yahooClose(context, LONDON, TimeFrame.D, Instant.parse("2026-03-10T00:00:00Z")), closes(context, LONDON, TimeFrame.D).get(index));
            assertEquals(yahooClose(context, LONDON, TimeFrame.D, Instant.parse("2026-03-12T00:00:00Z")), closes(context, LONDON, TimeFrame.D).get(index + 1));
            assertMatchesYahoo(context, PARIS, TimeFrame.D);
            assertMatchesYahoo(context, NEW_YORK, TimeFrame.D);
            assertMatchesYahoo(context, LONDON, TimeFrame.WK);
        }

        // Avec 10 %, l'union complète 17 h à Londres (fermé) par 16 h, et la même heure à Paris par la précédente.
        @Test
        @DisplayName("En union HR, une heure où une bourse est fermée reprend l'heure précédente")
        void shouldFillClosedHoursInUnion() throws DataContextException {
            YahooPeriod week = YahooPeriod.recentWeek();
            FullDataContext context = loading.mode(CommonGridMode.UNION).maxCompletedShare(0.10).load(week.start(), week.end(), List.of(TimeFrame.HR), EUROPE);

            assertMatchesYahoo(context, PARIS, TimeFrame.HR);
            assertMatchesYahoo(context, LONDON, TimeFrame.HR);
        }

        @Test
        @DisplayName("En union D, un férié local reprend la veille")
        void shouldFillLocalHolidays() throws DataContextException {
            FullDataContext context = loading.mode(CommonGridMode.UNION).load(SPRING_START, SPRING_END, List.of(TimeFrame.D), ALL);

            assertTrue(dates(context, PARIS, TimeFrame.D).contains(Instant.parse("2026-05-01T00:00:00Z")));
            assertMatchesYahoo(context, PARIS, TimeFrame.D);
            assertMatchesYahoo(context, LONDON, TimeFrame.D);
            assertMatchesYahoo(context, NEW_YORK, TimeFrame.D);
        }

        @Test
        @DisplayName("En MI30 avec un seuil de 20 %, Paris et New York ont les mêmes dates et les prix de Yahoo")
        void shouldAlignParisAndNewYorkHalfHours() throws DataContextException {
            FullDataContext context = loading.maxCompletedShare(0.20).load(newYorkStart(), newYorkEnd(), List.of(TimeFrame.MI30), List.of(PARIS, NEW_YORK));

            assertEquals(dates(context, PARIS, TimeFrame.MI30), dates(context, NEW_YORK, TimeFrame.MI30));
            assertMatchesYahoo(context, PARIS, TimeFrame.MI30);
            assertMatchesYahoo(context, NEW_YORK, TimeFrame.MI30);
        }

        @ParameterizedTest
        @EnumSource(value = TimeFrame.class, names = {"WK", "D", "HR"})
        @DisplayName("Un second chargement, lu dans le CSV, donne les mêmes séries")
        void shouldReloadSameSeries(TimeFrame timeFrame) throws DataContextException {
            YahooPeriod week = YahooPeriod.recentWeek();
            List<TimeFrame> timeFrames = List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR);
            Instant start = week.start().minus(Duration.ofDays(21));
            FullDataContext first = loading.load(start, week.end(), timeFrames, EUROPE);

            FullDataContext second = loading.load(start, week.end(), timeFrames, EUROPE);

            assertEquals(dates(first, LONDON, timeFrame), dates(second, LONDON, timeFrame));
            assertEquals(closes(first, LONDON, timeFrame), closes(second, LONDON, timeFrame));
        }
    }

    /** Chaque date de la série porte la clôture de Yahoo à cette date ou, si Yahoo n'en a pas, la précédente. */
    private static void assertMatchesYahoo(FullDataContext context, Instrument instrument, TimeFrame timeFrame) {
        assertEquals(dates(context, instrument, timeFrame).stream().map(date -> yahooClose(context, instrument, timeFrame, date)).toList(),
                closes(context, instrument, timeFrame));
    }

    private static double yahooClose(FullDataContext context, Instrument instrument, TimeFrame timeFrame, Instant date) {
        // Une semaine de marge avant, pour le report ; après, pour avoir des semaines entières.
        return YahooReference.closeAt(instrument, timeFrame, Instant.ofEpochSecond(context.getStart()).minus(Duration.ofDays(7)),
                Instant.ofEpochSecond(context.getEnd()).plus(Duration.ofDays(4)), date);
    }

    /** Dernière bougie clôturée un jeudi à 15 h 40, heure de Londres. */
    private static Instant lastClosed(LocalDate thursday, TimeFrame timeFrame) {
        ZoneId london = LONDON.getZoneIdEnum().getZoneId();
        return switch (timeFrame) {
            case WK -> thursday.minusDays(6).atStartOfDay(ZoneOffset.UTC).toInstant();
            case D -> thursday.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            case HR -> thursday.atTime(14, 0).atZone(london).toInstant();
            case MI30 -> thursday.atTime(15, 0).atZone(london).toInstant();
            case MI, MI5, MI15 -> throw new IllegalArgumentException("not tested: " + timeFrame);
        };
    }

    /** Lundi à 10 h, heure de New York : la première date de la grille existe à Paris et à New York. */
    private static Instant newYorkStart() {
        return YahooPeriod.recentWeek().lastDay().minusDays(3).atTime(10, 0).atZone(NEW_YORK.getZoneIdEnum().getZoneId()).toInstant();
    }

    /** Jeudi à 10 h 40, heure de New York : les deux bourses sont ouvertes. */
    private static Instant newYorkEnd() {
        return YahooPeriod.recentWeek().lastDay().atTime(10, 40).atZone(NEW_YORK.getZoneIdEnum().getZoneId()).toInstant();
    }

    /** Des mardis et des jeudis : ouverts dans les trois pays, jamais deux de suite, jamais le premier ni le dernier jour. */
    private static Stream<LocalDate> removableDays() {
        return Stream.of("2026-03-10", "2026-03-12", "2026-03-17", "2026-03-19", "2026-04-14", "2026-04-16", "2026-04-21").map(LocalDate::parse);
    }
}
