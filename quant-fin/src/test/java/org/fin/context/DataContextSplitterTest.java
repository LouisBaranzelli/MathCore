package org.fin.context;

import org.fin.loading.DummyDataLoader;

import org.fin.loading.LoadingException;
import org.fin.instruments.Stock;
import org.fin.candles.CandleTimeSerie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link DataContextSplitter} : aucune bougie de test ne doit porter d'information
 * en estimation, quelle que soit l'unité de temps.
 * Contexte : du 20/02/2023 au 24/02/2023 (Paris), bougies journalières et horaires du DummyDataLoader.
 * Coupure au 22/02/2023 à 14 h : la bougie journalière du 22 est à cheval et ne doit être nulle part.
 */
@DisplayName("Découpage chronologique d'un contexte")
class DataContextSplitterTest {

    private static final long HOUR = 3_600;
    private static final long DAY = 24 * HOUR;

    private FullDataContext context;
    private long splitAt;

    @BeforeEach
    void setUp() throws LoadingException {
        long start = TimeTools.fromDateTimeStringToLong("2023-02-20T00:00:00", ZoneIdEnum.EUROPE_PARIS);
        long end = TimeTools.fromDateTimeStringToLong("2023-02-24T00:00:00", ZoneIdEnum.EUROPE_PARIS);
        context = new FullDataContext(start, end, new StubImputationStrategy(), List.of(new DummyDataLoader()),
                List.of(Stock.AI), List.of(TimeFrame.D, TimeFrame.HR));
        splitAt = TimeTools.fromDateTimeStringToLong("2023-02-22T14:00:00", ZoneIdEnum.EUROPE_PARIS);
    }

    @Test
    @DisplayName("La dernière bougie horaire d'estimation se termine à la coupure")
    void hourlyEstimationShouldEndAtSplit() {
        CandleTimeSerie estimation = DataContextSplitter.split(context, splitAt).estimation().getCandleTimeSerie(Stock.AI, TimeFrame.HR);

        assertEquals(splitAt - HOUR, estimation.getTimestamp(estimation.size() - 1));
    }

    @Test
    @DisplayName("La première bougie horaire de test s'ouvre à la coupure")
    void hourlyTestShouldStartAtSplit() {
        CandleTimeSerie testPeriod = DataContextSplitter.split(context, splitAt).test().getCandleTimeSerie(Stock.AI, TimeFrame.HR);

        assertEquals(splitAt, testPeriod.getTimestamp(0));
    }

    /** La bougie du 22 se clôture après 14 h : la garder en estimation ferait fuir l'après-midi. */
    @Test
    @DisplayName("Exclut de l'estimation la bougie journalière à cheval sur la coupure")
    void dailyEstimationShouldStopBeforeStraddlingCandle() {
        long day21 = utc("2023-02-21T00:00:00");

        CandleTimeSerie estimation = DataContextSplitter.split(context, splitAt).estimation().getCandleTimeSerie(Stock.AI, TimeFrame.D);

        assertEquals(day21, estimation.getTimestamp(estimation.size() - 1));
    }

    @Test
    @DisplayName("Commence le test journalier au lendemain de la coupure")
    void dailyTestShouldStartNextDay() {
        long day23 = utc("2023-02-23T00:00:00");

        CandleTimeSerie testPeriod = DataContextSplitter.split(context, splitAt).test().getCandleTimeSerie(Stock.AI, TimeFrame.D);

        assertEquals(day23, testPeriod.getTimestamp(0));
    }

    /** Toutes unités confondues : la fin de la dernière bougie d'estimation précède l'ouverture de la première de test. */
    @Test
    @DisplayName("Aucune bougie journalière d'estimation ne se termine après l'ouverture d'une bougie horaire de test")
    void noInformationShouldLeakAcrossTimeFrames() {
        TemporalSplit split = DataContextSplitter.split(context, splitAt);
        CandleTimeSerie dailyEstimation = split.estimation().getCandleTimeSerie(Stock.AI, TimeFrame.D);
        CandleTimeSerie hourlyTest = split.test().getCandleTimeSerie(Stock.AI, TimeFrame.HR);

        assertTrue(dailyEstimation.getTimestamp(dailyEstimation.size() - 1) + DAY <= hourlyTest.getTimestamp(0));
    }

    /**
     * Bougies hebdomadaires datées du vendredi (convention de l'aligneur). Coupure le mercredi 15/02 à midi :
     * la semaine du 13 au 17 est à cheval. Elle se clôture deux jours après la coupure (look-ahead si elle
     * était en estimation) et contient lundi-mercredi (recouvrement si elle était en test).
     */
    @Test
    @DisplayName("Garde en estimation la dernière semaine terminée avant la coupure")
    void weeklyEstimationShouldEndWithLastCompleteWeek() throws LoadingException {
        CandleTimeSerie estimation = DataContextSplitter.split(weeklyContext(), wednesdayNoon()).estimation()
                .getCandleTimeSerie(Stock.AI, TimeFrame.WK);

        assertEquals(utc("2023-02-10T00:00:00"), estimation.getTimestamp(estimation.size() - 1));
    }

    @Test
    @DisplayName("Exclut du test la semaine à cheval sur la coupure")
    void weeklyTestShouldStartWithFirstWeekAfterSplit() throws LoadingException {
        CandleTimeSerie testPeriod = DataContextSplitter.split(weeklyContext(), wednesdayNoon()).test()
                .getCandleTimeSerie(Stock.AI, TimeFrame.WK);

        assertEquals(utc("2023-02-24T00:00:00"), testPeriod.getTimestamp(0));
    }

    /** Vendredis 03, 10, 17 et 24/02/2023. */
    private static FullDataContext weeklyContext() throws LoadingException {
        return new FullDataContext(paris("2023-02-03T00:00:00"), paris("2023-02-24T00:00:00"), new StubImputationStrategy(),
                List.of(new DummyDataLoader()), List.of(Stock.AI), List.of(TimeFrame.WK));
    }

    private static long wednesdayNoon() {
        return paris("2023-02-15T12:00:00");
    }

    /** Date commune d'une bougie journalière ou hebdomadaire. */
    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }

    private static long paris(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.EUROPE_PARIS);
    }

    @Test
    @DisplayName("Borne les périodes à la coupure")
    void shouldBoundPeriods() {
        TemporalSplit split = DataContextSplitter.split(context, splitAt);

        assertEquals(context.getStart(), split.estimation().getStart());
        assertEquals(splitAt, split.estimation().getEnd());
        assertEquals(splitAt, split.test().getStart());
        assertEquals(context.getEnd(), split.test().getEnd());
    }

    /** 4 jours, 25 % finaux : coupure au 23/02 à minuit. */
    @Test
    @DisplayName("Calcule la coupure à partir d'une part de la durée")
    void shouldSplitByShare() {
        long day23 = TimeTools.fromDateTimeStringToLong("2023-02-23T00:00:00", ZoneIdEnum.EUROPE_PARIS);

        assertEquals(day23, DataContextSplitter.split(context, 0.25).splitAt());
    }

    @ParameterizedTest(name = "share = {0}")
    @ValueSource(doubles = {0.0, 1.0, -0.1, Double.NaN})
    @DisplayName("Rejette une part hors de ]0, 1[")
    void shouldRejectInvalidShare(double share) {
        assertThrows(IllegalArgumentException.class, () -> DataContextSplitter.split(context, share));
    }

    @Test
    @DisplayName("Rejette une coupure hors du contexte")
    void shouldRejectSplitOutsideContext() {
        assertThrows(IllegalArgumentException.class, () -> DataContextSplitter.split(context, context.getEnd()));
    }

    @Test
    @DisplayName("Rejette un contexte nul")
    void shouldRejectNullContext() {
        assertThrows(NullPointerException.class, () -> DataContextSplitter.split(null, splitAt));
    }

    /** Coupure à 1 h du début : aucune bougie journalière n'est terminée en estimation. */
    @Test
    @DisplayName("Signale une période sans bougie complète")
    void shouldRejectEmptyPeriod() {
        TemporalSplit split = DataContextSplitter.split(context, context.getStart() + HOUR);

        assertThrows(IllegalStateException.class, () -> split.estimation().getCandleTimeSerie(Stock.AI, TimeFrame.D));
    }
}
