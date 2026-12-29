package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.CandleTimeGrid;
import org.fin.context.DataContext;
import org.fin.instruments.CountryIndex;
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
 * Tests de {@link StrategyRunner} avec une stratégie factice pilotée par β de la calibration :
 * β = 1 : dérive ; β = 2 : force 0,8 ; β = 3 : force 0,3 ; β = 4 : pression de sortie 0,9 (0,1 sinon).
 * Seuils : entrée 0,5, sortie 0,7. Le contexte n'est lu que pour son instant courant.
 */
@DisplayName("Exécution d'une stratégie sur son carnet")
class StrategyRunnerTest {

    private static final long NOW = 1_700_000_000L;

    private final List<EntryDecision<PairTradingCalibration>> decisions = new ArrayList<>();
    private final List<ExitDecision<PairTradingCalibration>> exits = new ArrayList<>();
    private final List<Candidate<PairTradingCalibration>> notified = new ArrayList<>();
    private StrategyBook<PairTradingCalibration> book;
    private StrategyRunner<PairTradingCalibration> runner;

    @BeforeEach
    void setUp() {
        book = new StrategyBook<>();
        runner = StrategyRunner.builder(new FakeStrategy(), book)
                .entryThreshold(0.5)
                .exitThreshold(0.7)
                .onEntry(decisions::add)
                .onExit(exits::add)
                .onCandidate(notified::add)
                .build();
    }

    private static PairCandidate candidate(Instrument dependent, Instrument hedge, double beta) {
        return new PairCandidate(new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, beta, 1.0, 5.0, 0L, 0.8), 0L);
    }

    @Test
    @DisplayName("Retire du carnet un candidat dont la relation ne tient plus")
    void shouldRemoveInvalidCandidate() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 1.0));

        runner.execute(new FixedTimeContext());

        assertTrue(book.getCandidates().isEmpty());
        assertTrue(decisions.isEmpty());
    }

    @Test
    @DisplayName("Émet une décision d'entrée au-dessus du seuil, avec sens, force et instant")
    void shouldEmitEntryAboveThreshold() {
        PairCandidate candidate = candidate(Indicator.VIX, Indicator.DXY, 2.0);
        book.addCandidate(candidate);

        runner.execute(new FixedTimeContext());

        assertEquals(List.of(new EntryDecision<>(candidate, Side.SHORT, 0.8, NOW)), decisions);
    }

    /** Le carnet ne change pas tant que le consommateur n'a pas ouvert la position. */
    @Test
    @DisplayName("Laisse le candidat dans le carnet après la décision")
    void shouldKeepCandidateUntilPositionOpened() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 2.0));

        runner.execute(new FixedTimeContext());

        assertEquals(1, book.getCandidates().size());
    }

    @Test
    @DisplayName("N'émet rien sous le seuil")
    void shouldNotEmitBelowThreshold() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 3.0));

        runner.execute(new FixedTimeContext());

        assertTrue(decisions.isEmpty());
        assertEquals(1, book.getCandidates().size());
    }

    @ParameterizedTest(name = "seuil = {0}")
    @ValueSource(doubles = {0.0, -0.1, 1.1, Double.NaN})
    @DisplayName("Rejette un seuil hors de ]0, 1]")
    void shouldRejectInvalidThreshold(double threshold) {
        StrategyRunner.Builder<PairTradingCalibration> builder = StrategyRunner.builder(new FakeStrategy(), book).entryThreshold(threshold);

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @ParameterizedTest(name = "seuil de sortie = {0}")
    @ValueSource(doubles = {0.0, 1.5})
    @DisplayName("Rejette un seuil de sortie hors de ]0, 1]")
    void shouldRejectInvalidExitThreshold(double threshold) {
        StrategyRunner.Builder<PairTradingCalibration> builder = StrategyRunner.builder(new FakeStrategy(), book).exitThreshold(threshold);

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    @DisplayName("Rejette un consommateur de sortie nul")
    void shouldRejectNullExitConsumer() {
        StrategyRunner.Builder<PairTradingCalibration> builder = StrategyRunner.builder(new FakeStrategy(), book);

        assertThrows(NullPointerException.class, () -> builder.onExit(null));
    }

    private static OpenPosition<PairTradingCalibration> position(double beta) {
        return new OpenPosition<>("p1", "pairs", Side.LONG, List.of(new FilledLeg(Indicator.VIX, Side.LONG, 1.0, Candle.randomCandle(0L)), new FilledLeg(Indicator.DXY, Side.SHORT, 2.0, Candle.randomCandle(0L))), 0L, candidate(Indicator.VIX, Indicator.DXY, beta).getCalibration());
    }

    @Test
    @DisplayName("Sort d'une position dont la relation ne tient plus, avec sa cause et sans évaluer la pression")
    void shouldExitInvalidatedPosition() {
        book.open(position(1.0));

        runner.execute(new FixedTimeContext());

        assertEquals(1, exits.size());
        assertEquals(ExitReason.DRIFT, exits.get(0).reason());
        assertTrue(Double.isNaN(exits.get(0).sellPressure()));
    }

    @Test
    @DisplayName("Sort d'une position dont la pression atteint le seuil")
    void shouldExitOnSellPressure() {
        OpenPosition<PairTradingCalibration> position = position(4.0);
        book.open(position);

        runner.execute(new FixedTimeContext());

        assertEquals(List.of(new ExitDecision<>(position, ExitReason.SELL_PRESSURE, 0.9, NOW)), exits);
    }

    @Test
    @DisplayName("Garde une position sous le seuil de sortie")
    void shouldHoldPositionBelowExitThreshold() {
        book.open(position(2.0));

        runner.execute(new FixedTimeContext());

        assertTrue(exits.isEmpty());
    }

    /** Le consommateur ferme la position après exécution, pas le runner. */
    @Test
    @DisplayName("Laisse la position dans le carnet après la décision de sortie")
    void shouldKeepPositionUntilClosed() {
        book.open(position(4.0));

        runner.execute(new FixedTimeContext());

        assertEquals(1, book.getOpenPositions().size());
    }

    @Test
    @DisplayName("Rejette un consommateur nul")
    void shouldRejectNullConsumer() {
        StrategyRunner.Builder<PairTradingCalibration> builder = StrategyRunner.builder(new FakeStrategy(), book);

        assertThrows(NullPointerException.class, () -> builder.onEntry(null));
    }

    /** Le screen factice renvoie VIX/DXY et CAC40/DXY. */
    @Test
    @DisplayName("Ajoute au carnet les candidats du screen")
    void screenShouldAddCandidatesToBook() {
        int added = runner.screen(new FixedTimeContext());

        assertEquals(2, added);
        assertEquals(2, book.getCandidates().size());
    }

    @Test
    @DisplayName("Notifie chaque candidat ajouté")
    void screenShouldNotifyAddedCandidates() {
        runner.screen(new FixedTimeContext());

        assertEquals(book.getCandidates(), notified);
    }

    /** VIX/DXY est déjà en position : son candidat est ignoré et non notifié. */
    @Test
    @DisplayName("Ne notifie pas un candidat ignoré car déjà en position")
    void screenShouldSkipRelationAlreadyInPosition() {
        book.open(position(2.0));
        int added = runner.screen(new FixedTimeContext());

        assertEquals(1, added);
        assertEquals(1, notified.size());
        assertEquals(CountryIndex.CAC40, notified.get(0).getCalibration().dependent());
    }

    @Test
    @DisplayName("Rejette un consommateur de candidats nul")
    void screenShouldRejectNullConsumer() {
        StrategyRunner.Builder<PairTradingCalibration> builder = StrategyRunner.builder(new FakeStrategy(), book);

        assertThrows(NullPointerException.class, () -> builder.onCandidate(null));
    }

    @Test
    @DisplayName("Rejette une stratégie nulle")
    void shouldRejectNullStrategy() {
        assertThrows(NullPointerException.class, () -> StrategyRunner.builder(null, book));
    }

    @Test
    @DisplayName("Rejette un carnet nul")
    void shouldRejectNullBook() {
        assertThrows(NullPointerException.class, () -> StrategyRunner.builder(new FakeStrategy(), null));
    }

    /** Sans configuration, le runner émet toute force non nulle et ignore les notifications. */
    @Test
    @DisplayName("Fonctionne avec les seuils et consommateurs par défaut")
    void shouldRunWithDefaults() {
        StrategyRunner<PairTradingCalibration> defaults = StrategyRunner.builder(new FakeStrategy(), book).build();

        int added = defaults.screen(new FixedTimeContext());
        defaults.execute(new FixedTimeContext());

        assertEquals(2, added);
        assertTrue(defaults.book() == book);
    }

    /** Stratégie factice pilotée par β. */
    private static final class FakeStrategy implements Strategy<PairTradingCalibration> {
        @Override
        public List<Candidate<PairTradingCalibration>> screen(DataContext history) {
            return List.of(candidate(Indicator.VIX, Indicator.DXY, 2.0), candidate(CountryIndex.CAC40, Indicator.DXY, 3.0));
        }

        @Override
        public Validity validity(PairTradingCalibration calibration, DataContext history) {
            return calibration.beta() == 1.0 ? Validity.DRIFT : Validity.VALID;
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
            return position.calibration().beta() == 4.0 ? 0.9 : 0.1;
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
        public CandleTimeGrid getTimeGrid(TimeFrame timeFrame) {
            throw new UnsupportedOperationException();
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
