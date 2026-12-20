package org.fin.strategies;

import org.fin.candles.CandleTimeSerie;
import org.fin.context.DataContext;
import org.fin.instruments.Indicator;
import org.fin.instruments.Instrument;
import org.fin.strategies.pairs.PairCandidate;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.timeserie.TimeFrame;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link StrategyRunner} avec une stratégie factice : validité et force fixées par β de la calibration
 * (β = 1 : invalide ; β = 2 : force 0,8 ; β = 3 : force 0,3). Le contexte n'est lu que pour son instant courant.
 */
@DisplayName("Exécution d'une stratégie sur son carnet")
class StrategyRunnerTest {

    private static final long NOW = 1_700_000_000L;

    private final List<EntryDecision<PairTradingCalibration>> decisions = new ArrayList<>();
    private StrategyBook<PairTradingCalibration> book;
    private StrategyRunner<PairTradingCalibration> runner;

    @BeforeEach
    void setUp() {
        book = new StrategyBook<>();
        runner = new StrategyRunner<>(new FakeStrategy(), 0.5, decisions::add);
    }

    private static PairCandidate candidate(Indicator dependent, Indicator hedge, double beta) {
        return new PairCandidate(new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, beta, 1.0, 5.0, 0L, 0.8), 0L);
    }

    @Test
    @DisplayName("Retire du carnet un candidat dont la relation ne tient plus")
    void shouldRemoveInvalidCandidate() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 1.0));

        runner.execute(book, new FixedTimeContext());

        assertTrue(book.getCandidates().isEmpty());
        assertTrue(decisions.isEmpty());
    }

    @Test
    @DisplayName("Émet une décision d'entrée au-dessus du seuil, avec sens, force et instant")
    void shouldEmitEntryAboveThreshold() {
        PairCandidate candidate = candidate(Indicator.VIX, Indicator.DXY, 2.0);
        book.addCandidate(candidate);

        runner.execute(book, new FixedTimeContext());

        assertEquals(List.of(new EntryDecision<>(candidate, Side.SHORT, 0.8, NOW)), decisions);
    }

    /** Le carnet ne change pas tant que le consommateur n'a pas ouvert la position. */
    @Test
    @DisplayName("Laisse le candidat dans le carnet après la décision")
    void shouldKeepCandidateUntilPositionOpened() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 2.0));

        runner.execute(book, new FixedTimeContext());

        assertEquals(1, book.getCandidates().size());
    }

    @Test
    @DisplayName("N'émet rien sous le seuil")
    void shouldNotEmitBelowThreshold() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 3.0));

        runner.execute(book, new FixedTimeContext());

        assertTrue(decisions.isEmpty());
        assertEquals(1, book.getCandidates().size());
    }

    @ParameterizedTest(name = "seuil = {0}")
    @ValueSource(doubles = {0.0, -0.1, 1.1, Double.NaN})
    @DisplayName("Rejette un seuil hors de ]0, 1]")
    void shouldRejectInvalidThreshold(double threshold) {
        assertThrows(IllegalArgumentException.class, () -> new StrategyRunner<>(new FakeStrategy(), threshold, decisions::add));
    }

    @Test
    @DisplayName("Rejette un consommateur nul")
    void shouldRejectNullConsumer() {
        assertThrows(NullPointerException.class, () -> new StrategyRunner<>(new FakeStrategy(), 0.5, null));
    }

    /** Stratégie factice pilotée par β. */
    private static final class FakeStrategy implements Strategy<PairTradingCalibration> {
        @Override
        public List<Candidate<PairTradingCalibration>> screen(DataContext history) {
            return List.of();
        }

        @Override
        public boolean isStillValid(PairTradingCalibration calibration, DataContext history) {
            return calibration.beta() != 1.0;
        }

        @Override
        public Side side(PairTradingCalibration calibration, DataContext history) {
            return Side.SHORT;
        }

        @Override
        public double strength(PairTradingCalibration calibration, DataContext history) {
            return calibration.beta() == 2.0 ? 0.8 : 0.3;
        }

        @Override
        public double sellPressure(OpenPosition<PairTradingCalibration> position, DataContext history) {
            return 0;
        }
    }

    /** Contexte réduit à son instant courant. */
    private static final class FixedTimeContext implements DataContext {
        @Override
        public CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long getCurrentTimestamp() {
            return NOW;
        }

        @Override
        public Set<Instrument> getInstruments() {
            return Set.of();
        }

        @Override
        public double getPercentLoaded() {
            return 1.0;
        }

        @Override
        public TimeFrame[] getTimeFrames() {
            return new TimeFrame[0];
        }

        @Override
        public long getStart() {
            return 0L;
        }

        @Override
        public long getEnd() {
            return NOW;
        }
    }
}
