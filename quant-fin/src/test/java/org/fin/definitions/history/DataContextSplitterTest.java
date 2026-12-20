package org.fin.definitions.history;

import org.fin.definitions.LoadingException;
import org.fin.definitions.assets.Stock;
import org.fin.definitions.candles.CandleTimeSerie;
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
 * Tests de {@link DataContextSplitter} : aucune bougie de validation ne doit porter d'information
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
    void hourlyInSampleShouldEndAtSplit() {
        CandleTimeSerie inSample = DataContextSplitter.split(context, splitAt).inSample().getCandleTimeSerie(Stock.AI, TimeFrame.HR);

        assertEquals(splitAt - HOUR, inSample.getTimestamp(inSample.size() - 1));
    }

    @Test
    @DisplayName("La première bougie horaire de validation s'ouvre à la coupure")
    void hourlyOutOfSampleShouldStartAtSplit() {
        CandleTimeSerie outOfSample = DataContextSplitter.split(context, splitAt).outOfSample().getCandleTimeSerie(Stock.AI, TimeFrame.HR);

        assertEquals(splitAt, outOfSample.getTimestamp(0));
    }

    /** La bougie du 22 se clôture après 14 h : la garder en estimation ferait fuir l'après-midi. */
    @Test
    @DisplayName("Exclut de l'estimation la bougie journalière à cheval sur la coupure")
    void dailyInSampleShouldStopBeforeStraddlingCandle() {
        long day21 = TimeTools.fromDateTimeStringToLong("2023-02-21T00:00:00", ZoneIdEnum.EUROPE_PARIS);

        CandleTimeSerie inSample = DataContextSplitter.split(context, splitAt).inSample().getCandleTimeSerie(Stock.AI, TimeFrame.D);

        assertEquals(day21, inSample.getTimestamp(inSample.size() - 1));
    }

    @Test
    @DisplayName("Commence la validation journalière au lendemain de la coupure")
    void dailyOutOfSampleShouldStartNextDay() {
        long day23 = TimeTools.fromDateTimeStringToLong("2023-02-23T00:00:00", ZoneIdEnum.EUROPE_PARIS);

        CandleTimeSerie outOfSample = DataContextSplitter.split(context, splitAt).outOfSample().getCandleTimeSerie(Stock.AI, TimeFrame.D);

        assertEquals(day23, outOfSample.getTimestamp(0));
    }

    /** Toutes unités confondues : la fin de la dernière bougie d'estimation précède l'ouverture de la première de validation. */
    @Test
    @DisplayName("Aucune bougie journalière d'estimation ne se termine après l'ouverture d'une bougie horaire de validation")
    void noInformationShouldLeakAcrossTimeFrames() {
        TemporalSplit split = DataContextSplitter.split(context, splitAt);
        CandleTimeSerie dailyInSample = split.inSample().getCandleTimeSerie(Stock.AI, TimeFrame.D);
        CandleTimeSerie hourlyOutOfSample = split.outOfSample().getCandleTimeSerie(Stock.AI, TimeFrame.HR);

        assertTrue(dailyInSample.getTimestamp(dailyInSample.size() - 1) + DAY <= hourlyOutOfSample.getTimestamp(0));
    }

    @Test
    @DisplayName("Borne les périodes à la coupure")
    void shouldBoundPeriods() {
        TemporalSplit split = DataContextSplitter.split(context, splitAt);

        assertEquals(context.getStart(), split.inSample().getStart());
        assertEquals(splitAt, split.inSample().getEnd());
        assertEquals(splitAt, split.outOfSample().getStart());
        assertEquals(context.getEnd(), split.outOfSample().getEnd());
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

        assertThrows(IllegalStateException.class, () -> split.inSample().getCandleTimeSerie(Stock.AI, TimeFrame.D));
    }
}
