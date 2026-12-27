package org.data.yahoofinance;

import org.fin.candles.Candle;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.instruments.GeographicInstrument;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.data.yahoofinance.YahooContexts.closeAt;
import static org.data.yahoofinance.YahooContexts.closes;
import static org.data.yahoofinance.YahooContexts.dailyClose;
import static org.data.yahoofinance.YahooContexts.dates;
import static org.data.yahoofinance.YahooContexts.days;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chargement d'un {@link FullDataContext} par le vrai {@link YahooFinanceLoader}, face à un Yahoo simulé (voir
 * {@link SimulatedYahoo}) : Paris, Londres et New York, unités de temps mélangées, bougies manquantes.
 * <p>
 * Avec un seuil de complétion à 0 %, un chargement réussi prouve qu'aucune date n'a été inventée ni perdue.
 */
@DisplayName("FullDataContext chargé par Yahoo : France, Royaume-Uni, États-Unis")
class YahooFullDataContextTest {

    private static final GeographicInstrument PARIS = Stock.TTE;
    private static final GeographicInstrument LONDON = Stock.HSBA;
    private static final GeographicInstrument NEW_YORK = Stock.AAPL;

    // Printemps 2026 : deux changements d'heure (8 mars aux États-Unis, 29 mars en Europe) et tous les fériés décalés.
    // Début le dimanche : le lundi 2 à 0 h UTC, la journée a déjà commencé à Paris (voir shouldSkipDayAlreadyStarted).
    private static final String SPRING_START = "2026-03-01T12:00:00";
    private static final String SPRING_END = "2026-06-01T00:00:00";

    @TempDir
    Path csvDirectory;

    private SimulatedYahoo yahoo;
    private YahooContexts contexts;

    @BeforeEach
    void setUp() {
        yahoo = new SimulatedYahoo(PARIS, LONDON, NEW_YORK);
        contexts = new YahooContexts(yahoo, csvDirectory);
    }

    static Stream<GeographicInstrument> instruments() {
        return Stream.of(PARIS, LONDON, NEW_YORK);
    }

    @Nested
    @DisplayName("Journalier et hebdomadaire, sans donnée manquante")
    class DailyAndWeekly {

        @ParameterizedTest
        @MethodSource("org.data.yahoofinance.YahooFullDataContextTest#instruments")
        @DisplayName("Seul, un instrument a exactement les séances de sa bourse")
        void shouldLoadEverySessionOfOneMarket(GeographicInstrument instrument) throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load(SPRING_START, SPRING_END, List.of(TimeFrame.D), instrument);

            assertEquals(sessions(instrument), days(context, instrument, TimeFrame.D));
        }

        // 65 jours de semaine, moins 03/04 (tous), 06/04 (FR, UK), 01/05 (FR), 04/05 (UK) et 25/05 (UK, US).
        @Test
        @DisplayName("Ensemble, les trois pays gardent les 60 jours où tous sont ouverts")
        void shouldKeepDaysOpenEverywhere() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK);

            assertEquals(60, context.getSize(TimeFrame.D));
            assertEquals(days(context, PARIS, TimeFrame.D), days(context, LONDON, TimeFrame.D));
            assertEquals(days(context, PARIS, TimeFrame.D), days(context, NEW_YORK, TimeFrame.D));
        }

        // Une erreur de fuseau décalerait New York d'un jour : le prix, propre à chaque séance, le montrerait.
        @ParameterizedTest
        @MethodSource("org.data.yahoofinance.YahooFullDataContextTest#instruments")
        @DisplayName("Chaque jour porte le prix de sa propre séance")
        void shouldGiveEachDayItsOwnPrice(GeographicInstrument instrument) throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK);

            assertEquals(days(context, instrument, TimeFrame.D).stream().map(day -> dailyClose(instrument, day)).toList(),
                    closes(context, instrument, TimeFrame.D));
        }

        @ParameterizedTest
        @MethodSource("org.data.yahoofinance.YahooFullDataContextTest#instruments")
        @DisplayName("Chaque semaine, datée du vendredi, porte le prix de sa dernière séance, même si le vendredi est férié")
        void shouldLoadEveryWeek(GeographicInstrument instrument) throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load(SPRING_START, SPRING_END, List.of(TimeFrame.WK), PARIS, LONDON, NEW_YORK);

            List<LocalDate> fridays = LocalDate.parse("2026-03-06").datesUntil(LocalDate.parse("2026-05-30"), Period.ofWeeks(1)).toList();
            assertEquals(fridays, days(context, instrument, TimeFrame.WK));
            assertEquals(fridays.stream().map(friday -> weeklyClose(instrument, friday)).toList(), closes(context, instrument, TimeFrame.WK));
        }

        // Le CSV construit la semaine avec les jours déjà enregistrés : le résultat doit être celui de Yahoo.
        @ParameterizedTest
        @MethodSource("org.data.yahoofinance.YahooFullDataContextTest#instruments")
        @DisplayName("Chargées avec les jours, les semaines sont les mêmes que chargées seules")
        void shouldLoadSameWeeksWithOrWithoutDays(GeographicInstrument instrument) throws DataContextException {
            FullDataContext alone = new YahooContexts(yahoo, csvDirectory.resolve("alone")).maxCompletedShare(0)
                    .load(SPRING_START, SPRING_END, List.of(TimeFrame.WK), instrument);
            FullDataContext mixed = contexts.maxCompletedShare(0)
                    .load(SPRING_START, SPRING_END, List.of(TimeFrame.WK, TimeFrame.D), instrument);

            assertEquals(days(alone, instrument, TimeFrame.WK), days(mixed, instrument, TimeFrame.WK));
            assertEquals(closes(alone, instrument, TimeFrame.WK), closes(mixed, instrument, TimeFrame.WK));
        }

        // Lundi 02/03 à 0 h UTC : 1 h à Paris, 0 h à Londres, encore dimanche à New York.
        @ParameterizedTest(name = "{0} commence le {1}")
        @CsvSource({"TTE.PA, 2026-03-03", "HSBA.L, 2026-03-02", "AAPL, 2026-03-02"})
        @DisplayName("Un jour déjà commencé, heure locale, au début demandé est écarté")
        void shouldSkipDayAlreadyStarted(String ticker, LocalDate expected) throws DataContextException {
            GeographicInstrument instrument = instruments().filter(candidate -> candidate.getTicker().equals(ticker)).findFirst().orElseThrow();

            FullDataContext context = contexts.load("2026-03-02T00:00:00", SPRING_END, List.of(TimeFrame.D), instrument);

            assertEquals(expected, days(context, instrument, TimeFrame.D).getFirst());
        }

        // Le 27/11 (New York) et le 24/12 (partout) ferment plus tôt : ce sont des jours normaux en D.
        @ParameterizedTest
        @MethodSource("org.data.yahoofinance.YahooFullDataContextTest#instruments")
        @DisplayName("Une séance écourtée est une journée comme une autre")
        void shouldLoadShortenedSessions(GeographicInstrument instrument) throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load("2026-10-19T00:00:00", "2026-12-25T00:00:00", List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK);

            assertEquals(dailyClose(instrument, LocalDate.parse("2026-11-27")), closeAt(context, instrument, TimeFrame.D, "2026-11-27T00:00:00"));
            assertEquals(dailyClose(instrument, LocalDate.parse("2026-12-24")), closeAt(context, instrument, TimeFrame.D, "2026-12-24T00:00:00"));
        }

        @Test
        @DisplayName("Un ticker inconnu de Yahoo arrête le chargement et est nommé")
        void shouldNameUnknownTicker() {
            YahooContexts withoutLondon = new YahooContexts(new SimulatedYahoo(PARIS, NEW_YORK), csvDirectory);

            DataContextException error = assertThrows(DataContextException.class,
                    () -> withoutLondon.load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK));

            assertTrue(error.getMessage().contains(LONDON.getLabel()));
        }

        // Jeudi 12/03 à 7 h UTC : la clôture de mercredi est connue partout, mais aucune bourse n'a ouvert.
        @ParameterizedTest
        @MethodSource("org.data.yahoofinance.YahooFullDataContextTest#instruments")
        @Disabled("À vérifier : le matin avant l'ouverture, le loader exige la bougie du jour, qui n'existe pas encore, alors que le contexte la cacherait")
        @DisplayName("Avant l'ouverture, le contexte se charge jusqu'à la veille")
        void shouldLoadBeforeOpening(GeographicInstrument instrument) throws DataContextException {
            yahoo.at("2026-03-12T07:00:00Z");

            FullDataContext context = contexts.load("2026-02-22T12:00:00", "2026-03-12T07:00:00", List.of(TimeFrame.D), instrument);

            assertEquals(LocalDate.parse("2026-03-11"), days(context, instrument, TimeFrame.D).getLast());
        }
    }

    @Nested
    @DisplayName("Fermé dans un pays, ouvert dans l'autre (UNION)")
    class Union {

        // Le 01/05 : Paris fermé, New York ouvert. Le 25/05 : l'inverse.
        @Test
        @DisplayName("Un jour férié local garde le dernier prix connu, l'autre pays a son vrai prix")
        void shouldCarryLastPriceOnLocalHoliday() throws DataContextException {
            FullDataContext context = contexts.union().load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, NEW_YORK);

            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-04-30")), closeAt(context, PARIS, TimeFrame.D, "2026-05-01T00:00:00"));
            assertEquals(dailyClose(NEW_YORK, LocalDate.parse("2026-05-01")), closeAt(context, NEW_YORK, TimeFrame.D, "2026-05-01T00:00:00"));
            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-05-25")), closeAt(context, PARIS, TimeFrame.D, "2026-05-25T00:00:00"));
            assertEquals(dailyClose(NEW_YORK, LocalDate.parse("2026-05-22")), closeAt(context, NEW_YORK, TimeFrame.D, "2026-05-25T00:00:00"));
        }

        // 64 jours où au moins une bourse est ouverte (le 03/04 est fermé partout) ; il en manque 2 à Paris, 3 à Londres.
        @Test
        @DisplayName("Les jours fériés locaux comptent dans le seuil")
        void shouldCountLocalHolidaysInThreshold() throws DataContextException {
            assertEquals(64, contexts.union().maxCompletedShare(3.0 / 64).load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK).getSize(TimeFrame.D));

            assertThrows(DataContextException.class, () -> contexts.maxCompletedShare(2.0 / 64)
                    .load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK));
        }
    }

    @Nested
    @DisplayName("Bougies manquantes")
    class MissingCandles {

        // Mercredi 11/03 à New York seulement.
        @ParameterizedTest(name = "prix à null : {0}")
        @ValueSource(booleans = {true, false})
        @DisplayName("Un jour manquant reprend toute la bougie de la veille, sans toucher aux autres instruments")
        void shouldFillMissingDay(boolean nullPrices) throws DataContextException {
            missing(nullPrices, NEW_YORK, TimeFrame.D, "2026-03-11T00:00:00");

            FullDataContext context = contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK);

            int index = days(context, NEW_YORK, TimeFrame.D).indexOf(LocalDate.parse("2026-03-11"));
            Candle filled = context.getCandleTimeSerie(NEW_YORK, TimeFrame.D).getCandle(index);
            Candle previous = context.getCandleTimeSerie(NEW_YORK, TimeFrame.D).getCandle(index - 1);
            assertEquals(dailyClose(NEW_YORK, LocalDate.parse("2026-03-10")), filled.close());
            assertEquals(List.of(previous.open(), previous.high(), previous.low(), previous.close(), previous.volume()),
                    List.of(filled.open(), filled.high(), filled.low(), filled.close(), filled.volume()));
            assertEquals(dailyClose(NEW_YORK, LocalDate.parse("2026-03-12")), closeAt(context, NEW_YORK, TimeFrame.D, "2026-03-12T00:00:00"));
            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-03-11")), closeAt(context, PARIS, TimeFrame.D, "2026-03-11T00:00:00"));
            assertEquals(dailyClose(LONDON, LocalDate.parse("2026-03-11")), closeAt(context, LONDON, TimeFrame.D, "2026-03-11T00:00:00"));
        }

        // Jeudi 02/04 manquant, puis Pâques : la date suivante, le mardi 07/04, a son vrai prix.
        @Test
        @DisplayName("Une veille de long week-end manquante est complétée par le mercredi")
        void shouldFillDayBeforeEaster() throws DataContextException {
            yahoo.withNullCandle(LONDON, TimeFrame.D, "2026-04-02T00:00:00");

            FullDataContext context = contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON);

            assertEquals(dailyClose(LONDON, LocalDate.parse("2026-04-01")), closeAt(context, LONDON, TimeFrame.D, "2026-04-02T00:00:00"));
            assertEquals(dailyClose(LONDON, LocalDate.parse("2026-04-07")), closeAt(context, LONDON, TimeFrame.D, "2026-04-07T00:00:00"));
        }

        // 60 dates : 3 manquantes font exactement 5 %.
        @Test
        @DisplayName("À exactement 5 % de dates manquantes, le contexte se charge")
        void shouldAcceptExactlyFivePercent() throws DataContextException {
            yahoo.withNullCandle(NEW_YORK, TimeFrame.D, "2026-03-11T00:00:00", "2026-04-14T00:00:00", "2026-05-13T00:00:00");

            assertEquals(60, contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK).getSize(TimeFrame.D));
        }

        @Test
        @DisplayName("Au-delà de 5 %, le contexte est refusé et l'erreur nomme l'instrument")
        void shouldRefuseMoreThanFivePercent() {
            yahoo.withNullCandle(NEW_YORK, TimeFrame.D, "2026-03-11T00:00:00", "2026-04-14T00:00:00", "2026-05-13T00:00:00", "2026-05-20T00:00:00");

            DataContextException error = assertThrows(DataContextException.class,
                    () -> contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK));

            assertTrue(error.getMessage().contains("AAPL D: 4 of 60"), error.getMessage());
        }

        // Le trou est sur un jour férié à Londres : la date n'est pas dans la grille commune.
        @Test
        @DisplayName("Un jour manquant qui n'est pas commun ne compte pas")
        void shouldIgnoreMissingDayOutsideCommonGrid() throws DataContextException {
            yahoo.withNullCandle(NEW_YORK, TimeFrame.D, "2026-05-04T00:00:00");

            assertEquals(60, contexts.maxCompletedShare(0).load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK).getSize(TimeFrame.D));
        }

        @Test
        @DisplayName("La première date manquante ne peut pas être complétée : le contexte est refusé")
        void shouldRefuseMissingFirstDate() {
            yahoo.withNullCandle(PARIS, TimeFrame.D, "2026-03-02T00:00:00");

            assertThrows(DataContextException.class, () -> contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, NEW_YORK));
        }

        // Mercredi 11 et jeudi 12 manquants : le jeudi est à deux jours de la dernière valeur.
        @ParameterizedTest(name = "tolérance de {0} jour(s) : chargé = {1}")
        @CsvSource({"1, false", "2, true"})
        @DisplayName("Un prix n'est pas reporté au-delà de la tolérance")
        void shouldNotCarryBeyondTolerance(int toleranceDays, boolean loaded) {
            yahoo.withNullCandle(PARIS, TimeFrame.D, "2026-03-11T00:00:00", "2026-03-12T00:00:00");
            contexts.tolerance(Duration.ofDays(toleranceDays));

            assertEquals(loaded, loads(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS));
        }

        // Le mercredi manque en D : la semaine et les heures de ce mercredi viennent de Yahoo et restent justes.
        @Test
        @DisplayName("Un trou en D ne déborde ni sur WK ni sur HR")
        void shouldKeepOtherTimeFramesIntact() throws DataContextException {
            yahoo.withNullCandle(PARIS, TimeFrame.D, "2026-03-11T00:00:00");

            FullDataContext context = contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR), PARIS);

            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-03-10")), closeAt(context, PARIS, TimeFrame.D, "2026-03-11T00:00:00"));
            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-03-13")), closeAt(context, PARIS, TimeFrame.WK, "2026-03-13T00:00:00"));
            assertEquals(priceAt("2026-03-11T11:00:00Z"), closeAt(context, PARIS, TimeFrame.HR, "2026-03-11T10:00:00"));
        }

        // Vendredi 13 manquant : le CSV, qui construit la semaine avec les jours, ne peut pas la donner.
        @Test
        @DisplayName("Sur 3 mois, la semaine d'un vendredi manquant en D vient de Yahoo")
        void shouldAskYahooForWeekWithoutFriday() throws DataContextException {
            yahoo.withNullCandle(PARIS, TimeFrame.D, "2026-03-13T00:00:00");

            FullDataContext context = contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.WK, TimeFrame.D), PARIS);

            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-03-13")), closeAt(context, PARIS, TimeFrame.WK, "2026-03-13T00:00:00"));
        }

        // Sur 6 mois, une semaine absente du CSV passe sous son seuil de 5 % : Yahoo n'est plus interrogé. Avec une tolérance
        // de moins de 7 jours, le contexte est refusé au lieu d'être faux.
        @Test
        @Disabled("À vérifier : sur plus de 20 semaines, la semaine d'un vendredi manquant en D reprend le prix de la semaine d'avant, alors que Yahoo a la bonne valeur")
        @DisplayName("Sur 6 mois, la semaine d'un vendredi manquant en D vient aussi de Yahoo")
        void shouldAskYahooForWeekWithoutFridayOnLongPeriod() throws DataContextException {
            yahoo.withNullCandle(PARIS, TimeFrame.D, "2026-03-13T00:00:00");

            FullDataContext context = contexts.tolerance(Duration.ofDays(8)).load("2026-01-04T12:00:00", "2026-07-01T00:00:00", List.of(TimeFrame.WK, TimeFrame.D), PARIS);

            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-03-13")), closeAt(context, PARIS, TimeFrame.WK, "2026-03-13T00:00:00"));
        }

        @Test
        @Disabled("À vérifier : une dernière bougie manquante arrête tout le chargement (« failed to reach ») au lieu d'être complétée comme les autres")
        @DisplayName("La dernière date manquante est complétée comme les autres")
        void shouldFillMissingLastDate() throws DataContextException {
            yahoo.withNullCandle(PARIS, TimeFrame.D, "2026-05-29T00:00:00");

            FullDataContext context = contexts.load(SPRING_START, "2026-05-30T00:00:00", List.of(TimeFrame.D), PARIS, NEW_YORK);

            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-05-28")), closes(context, PARIS, TimeFrame.D).getLast());
        }
    }

    @Nested
    @DisplayName("Intraday")
    class Intraday {

        // Semaine du 16/03, à Paris. La grille va de 9 h à 17 h : 9 bougies d'une heure par jour.
        @ParameterizedTest(name = "{0} : {1} bougies par jour")
        @CsvSource({"HR, 9", "MI30, 17", "MI15, 33", "MI5, 97", "MI, 481"})
        @DisplayName("Paris se charge sans date à compléter dans toutes les unités de temps")
        void shouldLoadParisIntraday(TimeFrame timeFrame, int candlesPerDay) throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load("2026-03-16T00:00:00", "2026-03-20T23:00:00", List.of(timeFrame), PARIS);

            assertEquals(5 * candlesPerDay, context.getSize(timeFrame));
            assertEquals(Instant.parse("2026-03-16T08:00:00Z"), dates(context, PARIS, timeFrame).getFirst());
        }

        // Fin à 15 h 59 UTC, séance encore ouverte à Londres. Heures communes : 9 h - 16 h UTC, puis 8 h - 15 h après le 29/03.
        @Test
        @DisplayName("Paris et Londres partagent les mêmes heures réelles avant et après le changement d'heure")
        void shouldAlignParisAndLondonHours() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load("2026-03-26T00:00:00", "2026-03-31T14:59:00", List.of(TimeFrame.HR), PARIS, LONDON);

            assertEquals(dates(context, PARIS, TimeFrame.HR), dates(context, LONDON, TimeFrame.HR));
            assertEquals(hoursOf(context, "2026-03-27"), IntStream.rangeClosed(9, 16).boxed().toList());
            assertEquals(hoursOf(context, "2026-03-30"), IntStream.rangeClosed(8, 15).boxed().toList());
        }

        @Test
        @DisplayName("Au même instant, Paris et Londres portent le prix de cet instant")
        void shouldGiveSamePriceAtSameInstant() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load("2026-03-23T00:00:00", "2026-03-27T15:59:00", List.of(TimeFrame.HR), PARIS, LONDON);

            assertEquals(priceAt("2026-03-25T11:00:00Z"), closeAt(context, PARIS, TimeFrame.HR, "2026-03-25T10:00:00"));
            assertEquals(priceAt("2026-03-25T11:00:00Z"), closeAt(context, LONDON, TimeFrame.HR, "2026-03-25T10:00:00"));
        }

        // 11 h manquante à Londres le 25/03 ; Paris garde son vrai prix.
        @Test
        @DisplayName("Une heure manquante reprend l'heure précédente du même instrument")
        void shouldFillMissingHour() throws DataContextException {
            yahoo.withoutCandle(LONDON, TimeFrame.HR, "2026-03-25T11:00:00");

            FullDataContext context = contexts.load("2026-03-23T00:00:00", "2026-03-27T15:59:00", List.of(TimeFrame.HR), PARIS, LONDON);

            assertEquals(priceAt("2026-03-25T11:00:00Z"), closeAt(context, LONDON, TimeFrame.HR, "2026-03-25T11:00:00"));
            assertEquals(priceAt("2026-03-25T12:00:00Z"), closeAt(context, PARIS, TimeFrame.HR, "2026-03-25T11:00:00"));
        }

        // Première heure commune du mercredi : le prix reporté est celui de la veille au soir.
        @Test
        @DisplayName("Une première heure manquante reprend la dernière heure de la veille")
        void shouldFillOpeningHourWithPreviousEvening() throws DataContextException {
            yahoo.withoutCandle(PARIS, TimeFrame.HR, "2026-03-25T09:00:00");

            FullDataContext context = contexts.load("2026-03-23T00:00:00", "2026-03-27T22:00:00", List.of(TimeFrame.HR), PARIS);

            assertEquals(priceAt("2026-03-24T16:30:00Z"), closeAt(context, PARIS, TimeFrame.HR, "2026-03-25T08:00:00"));
        }

        // Du lundi 16 au mercredi 18/03, 5 h d'écart : ouverture à 14 h 30, heure de Paris. La grille contient aussi 9 h à New
        // York, bourse fermée : il faut relever le seuil, et cette date reprend le prix de la veille.
        @Test
        @DisplayName("En relevant le seuil, Paris et New York s'alignent en MI30 sur leurs heures communes")
        void shouldAlignParisAndNewYorkHalfHours() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0.25).load("2026-03-16T14:00:00", "2026-03-18T15:05:00", List.of(TimeFrame.MI30), PARIS, NEW_YORK);

            assertEquals(dates(context, PARIS, TimeFrame.MI30), dates(context, NEW_YORK, TimeFrame.MI30));
            assertEquals(priceAt("2026-03-17T14:00:00Z"), closeAt(context, PARIS, TimeFrame.MI30, "2026-03-17T13:30:00"));
            assertEquals(priceAt("2026-03-17T14:00:00Z"), closeAt(context, NEW_YORK, TimeFrame.MI30, "2026-03-17T13:30:00"));
            assertEquals(priceAt("2026-03-16T20:00:00Z"), closeAt(context, NEW_YORK, TimeFrame.MI30, "2026-03-17T13:00:00"));
        }

        // Ouverture américaine : 15 h 30 à Paris, mais 14 h 30 entre le 8 et le 29 mars.
        @Test
        @Disabled("À vérifier : horaires 9 h - 17 h pour tous les pays. Yahoo donne 9 h 30, 10 h 30... à New York, la grille attend 9 h, 10 h : aucune bougie HR ne correspond")
        @DisplayName("New York se charge en HR")
        void shouldLoadNewYorkHours() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load("2026-03-16T00:00:00", "2026-03-20T23:00:00", List.of(TimeFrame.HR), NEW_YORK);

            assertEquals(35, context.getSize(TimeFrame.HR));
            assertEquals(Instant.parse("2026-03-16T13:30:00Z"), dates(context, NEW_YORK, TimeFrame.HR).getFirst());
        }

        @Test
        @Disabled("À vérifier : horaires 9 h - 17 h pour tous les pays. En MI30 la grille attend 9 h, 16 h, 16 h 30 et 17 h à New York, où la bourse est fermée")
        @DisplayName("New York se charge en MI30")
        void shouldLoadNewYorkHalfHours() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load("2026-03-16T00:00:00", "2026-03-20T23:00:00", List.of(TimeFrame.MI30), NEW_YORK);

            assertEquals(65, context.getSize(TimeFrame.MI30));
        }

        @Test
        @Disabled("À vérifier : horaires 9 h - 17 h pour tous les pays. Londres ouvre de 8 h à 16 h 30, la bougie de 17 h attendue n'existe pas")
        @DisplayName("Londres se charge en HR jusqu'à la fin de la séance")
        void shouldLoadLondonFullDays() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load("2026-03-16T00:00:00", "2026-03-20T23:00:00", List.of(TimeFrame.HR), LONDON);

            assertEquals(45, context.getSize(TimeFrame.HR));
        }

        @Test
        @Disabled("À vérifier : la grille s'arrête à la bougie de 17 h, la fin de séance (17 h - 17 h 30) manque en MI15, MI5 et MI")
        @DisplayName("Paris garde le dernier quart d'heure de la séance")
        void shouldKeepLastQuarterInParis() throws DataContextException {
            FullDataContext context = contexts.load("2026-03-16T00:00:00", "2026-03-20T23:00:00", List.of(TimeFrame.MI15), PARIS);

            assertEquals(Instant.parse("2026-03-20T16:15:00Z"), dates(context, PARIS, TimeFrame.MI15).getLast());
        }

        // Bourse ouverte de 9 h à 14 h 05 le 24/12.
        @Test
        @Disabled("À vérifier : une séance écourtée n'a pas de bougie à 17 h, un contexte HR finissant le 24 décembre ne se charge pas")
        @DisplayName("Un contexte HR peut finir le 24 décembre")
        void shouldLoadHoursOnShortenedDay() throws DataContextException {
            FullDataContext context = contexts.load("2026-12-14T00:00:00", "2026-12-24T23:00:00", List.of(TimeFrame.HR), PARIS);

            assertEquals(Instant.parse("2026-12-24T13:00:00Z"), dates(context, PARIS, TimeFrame.HR).getLast());
        }

        @Test
        @Disabled("À vérifier : une fenêtre courte à cheval sur un week-end lève une IllegalStateException (nombre d'essais limité dans TimeGridFactory)")
        @DisplayName("Une fenêtre HR du vendredi après-midi au lundi matin se charge")
        void shouldLoadHoursAcrossWeekend() throws DataContextException {
            FullDataContext context = contexts.load("2026-03-20T15:00:00", "2026-03-23T08:59:00", List.of(TimeFrame.HR), PARIS);

            assertEquals(List.of(Instant.parse("2026-03-20T15:00:00Z"), Instant.parse("2026-03-20T16:00:00Z")), dates(context, PARIS, TimeFrame.HR));
        }
    }

    @Nested
    @DisplayName("Unités de temps mélangées")
    class MixedTimeFrames {

        private static final List<TimeFrame> MIXED = List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR, TimeFrame.MI30);

        // Fin le vendredi 27/03 à 15 h 59 UTC, en séance : ni le jour ni la semaine ne sont clôturés.
        @ParameterizedTest(name = "{0} : dernière bougie {1}")
        @CsvSource({"WK, 2026-03-20T00:00:00Z", "D, 2026-03-26T00:00:00Z", "HR, 2026-03-27T14:00:00Z", "MI30, 2026-03-27T15:00:00Z"})
        @DisplayName("Chaque unité de temps s'arrête à sa dernière bougie clôturée, la même à Paris et à Londres")
        void shouldEndEachTimeFrameWithItsLastClosedCandle(TimeFrame timeFrame, Instant expected) throws DataContextException {
            FullDataContext context = contexts.load("2026-03-02T00:00:00", "2026-03-27T15:59:00", MIXED, PARIS, LONDON);

            assertEquals(expected, dates(context, PARIS, timeFrame).getLast());
            assertEquals(dates(context, PARIS, timeFrame), dates(context, LONDON, timeFrame));
        }

        // Le jeudi 26/03 à 16 h 30 UTC, fin de séance à Paris.
        @Test
        @DisplayName("La dernière heure et la journée finissent au même prix")
        void shouldAgreeOnDailyAndHourlyClose() throws DataContextException {
            FullDataContext context = contexts.load("2026-03-02T00:00:00", "2026-03-27T22:00:00", MIXED, PARIS);

            assertEquals(closeAt(context, PARIS, TimeFrame.D, "2026-03-26T00:00:00"), closeAt(context, PARIS, TimeFrame.HR, "2026-03-26T16:00:00"));
            assertEquals(closeAt(context, PARIS, TimeFrame.D, "2026-03-26T00:00:00"), closeAt(context, PARIS, TimeFrame.MI30, "2026-03-26T16:00:00"));
            assertEquals(closeAt(context, PARIS, TimeFrame.D, "2026-03-20T00:00:00"), closeAt(context, PARIS, TimeFrame.WK, "2026-03-20T00:00:00"));
        }

        // Trois pays en WK et D : les fériés changent la grille D mais pas la grille WK.
        @Test
        @DisplayName("Les trois pays se chargent ensemble en D et WK")
        void shouldMixDaysAndWeeksForThreeCountries() throws DataContextException {
            FullDataContext context = contexts.maxCompletedShare(0).load(SPRING_START, SPRING_END, List.of(TimeFrame.D, TimeFrame.WK), PARIS, LONDON, NEW_YORK);

            assertEquals(60, context.getSize(TimeFrame.D));
            assertEquals(13, context.getSize(TimeFrame.WK));
        }

        // Une seule unité de temps incomplète suffit : 2 semaines sur 13 font 15 %.
        @Test
        @DisplayName("Une seule unité de temps trop incomplète refuse tout le contexte")
        void shouldRefuseWhenOneTimeFrameIsIncomplete() {
            yahoo.withNullCandle(NEW_YORK, TimeFrame.WK, "2026-03-16T00:00:00", "2026-04-13T00:00:00");

            DataContextException error = assertThrows(DataContextException.class,
                    () -> contexts.load(SPRING_START, SPRING_END, List.of(TimeFrame.WK), PARIS, NEW_YORK));

            assertTrue(error.getMessage().contains("AAPL WK: 2 of 13"), error.getMessage());
        }
    }

    @Nested
    @DisplayName("Second chargement depuis le CSV")
    class CsvReload {

        @ParameterizedTest
        @EnumSource(value = TimeFrame.class, names = {"D", "WK", "HR"})
        @DisplayName("Recharger donne les mêmes séries, trou compris, sans rappeler Yahoo")
        void shouldReloadFromCsvWithoutYahoo(TimeFrame timeFrame) throws DataContextException {
            yahoo.withNullCandle(PARIS, TimeFrame.D, "2026-03-11T00:00:00").withNullCandle(PARIS, TimeFrame.HR, "2026-03-11T11:00:00");
            FullDataContext first = contexts.load(SPRING_START, "2026-04-30T14:59:00", List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR), PARIS, LONDON);
            int requests = yahoo.requests().size();

            FullDataContext second = contexts.load(SPRING_START, "2026-04-30T14:59:00", List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR), PARIS, LONDON);

            assertEquals(requests, yahoo.requests().size());
            assertEquals(dates(first, PARIS, timeFrame), dates(second, PARIS, timeFrame));
            assertEquals(closes(first, PARIS, timeFrame), closes(second, PARIS, timeFrame));
            assertEquals(closes(first, LONDON, timeFrame), closes(second, LONDON, timeFrame));
        }

        // En séance le mercredi 11/03 à 14 h UTC : le prix du jour est provisoire, il ne doit ni se voir ni rester dans le CSV.
        @Test
        @DisplayName("Un prix provisoire est caché en séance, puis remplacé par la clôture le lendemain")
        void shouldReplaceProvisionalPriceNextDay() throws DataContextException {
            yahoo.at("2026-03-11T14:00:00Z");
            FullDataContext during = contexts.load("2026-02-22T12:00:00", "2026-03-11T14:00:00", List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK);

            yahoo.at("2026-03-12T21:00:00Z");
            FullDataContext after = contexts.load("2026-02-22T12:00:00", "2026-03-12T21:00:00", List.of(TimeFrame.D), PARIS, LONDON, NEW_YORK);

            assertEquals(LocalDate.parse("2026-03-10"), days(during, PARIS, TimeFrame.D).getLast());
            assertEquals(dailyClose(PARIS, LocalDate.parse("2026-03-11")), closeAt(after, PARIS, TimeFrame.D, "2026-03-11T00:00:00"));
            assertEquals(dailyClose(NEW_YORK, LocalDate.parse("2026-03-11")), closeAt(after, NEW_YORK, TimeFrame.D, "2026-03-11T00:00:00"));
        }

        // Le CSV s'arrête au 17/04 : la suite vient de Yahoo.
        @Test
        @DisplayName("Allonger la période complète le CSV avec Yahoo")
        void shouldExtendPeriodWithYahoo() throws DataContextException {
            contexts.load(SPRING_START, "2026-04-18T00:00:00", List.of(TimeFrame.D), PARIS, NEW_YORK);

            FullDataContext extended = contexts.maxCompletedShare(0).load(SPRING_START, SPRING_END, List.of(TimeFrame.D), PARIS, NEW_YORK);

            assertEquals(days(extended, NEW_YORK, TimeFrame.D).stream().map(day -> dailyClose(NEW_YORK, day)).toList(),
                    closes(extended, NEW_YORK, TimeFrame.D));
        }
    }

    private void missing(boolean nullPrices, GeographicInstrument instrument, TimeFrame timeFrame, String date) {
        yahoo = nullPrices ? yahoo.withNullCandle(instrument, timeFrame, date) : yahoo.withoutCandle(instrument, timeFrame, date);
    }

    private boolean loads(String start, String end, List<TimeFrame> timeFrames, GeographicInstrument... instruments) {
        try {
            contexts.load(start, end, timeFrames, instruments);
            return true;
        } catch (DataContextException e) {
            return false;
        }
    }

    private static List<LocalDate> sessions(GeographicInstrument instrument) {
        return LocalDate.parse("2026-03-02").datesUntil(LocalDate.parse("2026-06-01"))
                .filter(day -> SimulatedYahoo.isOpen(instrument, day))
                .toList();
    }

    /** Clôture de la dernière séance de la semaine finissant ce vendredi. */
    private static double weeklyClose(GeographicInstrument instrument, LocalDate friday) {
        LocalDate lastSession = friday.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).datesUntil(friday.plusDays(1))
                .filter(day -> SimulatedYahoo.isOpen(instrument, day))
                .reduce((first, second) -> second)
                .orElseThrow();
        return dailyClose(instrument, lastSession);
    }

    private static double priceAt(String instant) {
        return SimulatedYahoo.priceAt(Instant.parse(instant));
    }

    /** Heures UTC des bougies de Paris ce jour-là. */
    private static List<Integer> hoursOf(FullDataContext context, String day) {
        return dates(context, PARIS, TimeFrame.HR).stream()
                .filter(date -> date.toString().startsWith(day))
                .map(date -> Integer.parseInt(date.toString().substring(11, 13)))
                .toList();
    }
}
