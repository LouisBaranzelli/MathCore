package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.instruments.CountryIndex;
import org.fin.instruments.Indicator;
import org.fin.instruments.Instrument;
import org.fin.strategies.pairs.PairCandidate;
import org.fin.strategies.pairs.PairKey;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link StrategyBook} : indexation par clé de relation, exclusivité candidat / position. */
@DisplayName("Carnet d'une stratégie")
class StrategyBookTest {

    private StrategyBook<PairTradingCalibration> book;

    @BeforeEach
    void setUp() {
        book = new StrategyBook<>();
    }

    private static PairTradingCalibration calibration(Instrument dependent, Instrument hedge, double beta) {
        return calibration(dependent, hedge, TimeFrame.D, beta);
    }

    private static PairTradingCalibration calibration(Instrument dependent, Instrument hedge, TimeFrame timeFrame, double beta) {
        return new PairTradingCalibration(dependent, hedge, timeFrame, 0.0, beta, 1.0, 5.0, 0L, 0.8);
    }

    private static PairCandidate candidate(Instrument dependent, Instrument hedge, double beta) {
        return new PairCandidate(calibration(dependent, hedge, beta), 0L);
    }

    private static OpenPosition<PairTradingCalibration> position(PairTradingCalibration calibration) {
        return new OpenPosition<>("p1", "pairs", Side.LONG, List.of(new FilledLeg(Indicator.VIX, Side.LONG, 1.0, Candle.randomCandle(0L)), new FilledLeg(Indicator.DXY, Side.SHORT, 2.0, Candle.randomCandle(0L))), 0L, calibration);
    }

    @Test
    @DisplayName("La clé d'une paire ignore α, β et la date")
    void keyShouldIgnoreEstimatedParameters() {
        assertEquals(new PairKey(Indicator.VIX, Indicator.DXY), calibration(Indicator.VIX, Indicator.DXY, 2.0).key());
        assertEquals(calibration(Indicator.VIX, Indicator.DXY, 2.0).key(), calibration(Indicator.VIX, Indicator.DXY, 3.5).key());
    }

    /** Même instruments, même risque : l'unité de temps ne distingue pas deux relations. */
    @Test
    @DisplayName("La clé d'une paire ignore l'unité de temps")
    void keyShouldIgnoreTimeFrame() {
        assertEquals(calibration(Indicator.VIX, Indicator.DXY, TimeFrame.D, 2.0).key(), calibration(Indicator.VIX, Indicator.DXY, TimeFrame.HR, 2.0).key());
    }

    /** Une position ouverte en D bloque le candidat de la même paire en HR. */
    @Test
    @DisplayName("Ignore le candidat d'une autre unité de temps si la paire est en position")
    void shouldIgnoreCandidateOfOtherTimeFrameWhenInPosition() {
        book.open(position(calibration(Indicator.VIX, Indicator.DXY, TimeFrame.D, 2.0)));

        book.addCandidate(new PairCandidate(calibration(Indicator.VIX, Indicator.DXY, TimeFrame.HR, 2.0), 0L));

        assertTrue(book.getCandidates().isEmpty());
    }

    /** A/B et B/A portent le même risque : une recalibration qui inverse le sens retrouve la même relation. */
    @Test
    @DisplayName("La clé d'une paire ignore le sens de la régression")
    void keyShouldIgnoreOrientation() {
        assertEquals(calibration(Indicator.VIX, Indicator.DXY, 2.0).key(), calibration(Indicator.DXY, Indicator.VIX, 0.5).key());
    }

    /** Deux paires partageant le même hedge sont deux relations distinctes. */
    @Test
    @DisplayName("Garde deux paires de même hedge")
    void shouldKeepPairsSharingHedge() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 2.0));
        book.addCandidate(candidate(CountryIndex.CAC40, Indicator.DXY, 0.5));

        assertEquals(2, book.getCandidates().size());
    }

    @Test
    @DisplayName("Remplace le candidat de même clé par la calibration la plus récente")
    void shouldReplaceCandidateWithSameKey() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 2.0));
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 3.5));

        List<Candidate<PairTradingCalibration>> candidates = book.getCandidates();
        assertEquals(1, candidates.size());
        assertEquals(3.5, candidates.get(0).getCalibration().beta(), 0.0);
    }

    @Test
    @DisplayName("Retire le candidat à l'ouverture de la position")
    void openShouldMoveCandidateToPosition() {
        PairCandidate candidate = candidate(Indicator.VIX, Indicator.DXY, 2.0);
        book.addCandidate(candidate);

        book.open(position(candidate.getCalibration()));

        assertTrue(book.getCandidates().isEmpty());
        assertEquals(1, book.getOpenPositions().size());
    }

    @Test
    @DisplayName("Ignore un candidat sur une relation déjà en position")
    void shouldIgnoreCandidateWhenPositionOpen() {
        book.open(position(calibration(Indicator.VIX, Indicator.DXY, 2.0)));

        assertFalse(book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 3.5)));
        assertTrue(book.getCandidates().isEmpty());
    }

    @Test
    @DisplayName("Refuse une deuxième position sur la même relation")
    void shouldRejectSecondPositionOnSameRelation() {
        book.open(position(calibration(Indicator.VIX, Indicator.DXY, 2.0)));

        assertThrows(IllegalStateException.class, () -> book.open(position(calibration(Indicator.VIX, Indicator.DXY, 3.5))));
    }

    @Test
    @DisplayName("Retire un candidat par sa clé")
    void shouldRemoveCandidateByKey() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 2.0));

        book.removeCandidate(candidate(Indicator.VIX, Indicator.DXY, 3.5));

        assertTrue(book.getCandidates().isEmpty());
    }

    @Test
    @DisplayName("Rejette un candidat nul")
    void shouldRejectNullCandidate() {
        assertThrows(NullPointerException.class, () -> book.addCandidate(null));
    }

    private static ClosePosition<PairTradingCalibration> closed(OpenPosition<PairTradingCalibration> position) {
        return new ClosePosition<>(position, Map.of(Indicator.VIX, Candle.randomCandle(10L), Indicator.DXY, Candle.randomCandle(10L)),
                10L, ExitReason.SELL_PRESSURE);
    }

    @Test
    @DisplayName("Déplace une position clôturée vers l'historique")
    void closeShouldMovePositionToHistory() {
        OpenPosition<PairTradingCalibration> position = position(calibration(Indicator.VIX, Indicator.DXY, 2.0));
        ClosePosition<PairTradingCalibration> closed = closed(position);
        book.open(position);

        book.close(closed);

        assertTrue(book.getOpenPositions().isEmpty());
        assertEquals(List.of(closed), book.getClosePositions());
    }

    /** L'historique n'est pas indexé par clé : un deuxième aller-retour n'écrase pas le premier. */
    @Test
    @DisplayName("Garde chaque clôture d'une même relation, dans l'ordre")
    void closeShouldKeepEveryRoundTrip() {
        ClosePosition<PairTradingCalibration> first = closed(position(calibration(Indicator.VIX, Indicator.DXY, 2.0)));
        ClosePosition<PairTradingCalibration> second = closed(position(calibration(Indicator.VIX, Indicator.DXY, 3.5)));

        book.open(first.position());
        book.close(first);
        book.open(second.position());
        book.close(second);

        assertEquals(List.of(first, second), book.getClosePositions());
    }

    @Test
    @DisplayName("Refuse de clôturer une position absente, sans toucher à l'historique")
    void closeShouldRejectUnknownPosition() {
        ClosePosition<PairTradingCalibration> closed = closed(position(calibration(Indicator.VIX, Indicator.DXY, 2.0)));

        assertThrows(IllegalStateException.class, () -> book.close(closed));
        assertTrue(book.getClosePositions().isEmpty());
    }

    /** Même relation mais autre position : l'historique décrirait une entrée qui n'a pas eu lieu. */
    @Test
    @DisplayName("Refuse de clôturer une autre position que celle ouverte sur la relation")
    void closeShouldRejectOtherPositionOnSameRelation() {
        OpenPosition<PairTradingCalibration> opened = position(calibration(Indicator.VIX, Indicator.DXY, 2.0));
        book.open(opened);
        ClosePosition<PairTradingCalibration> other = closed(position(calibration(Indicator.VIX, Indicator.DXY, 3.5)));

        assertThrows(IllegalStateException.class, () -> book.close(other));
        assertEquals(List.of(opened), book.getOpenPositions());
    }

    /** VIX/DXY est déjà en position : son candidat est ignoré, CAC40/DXY reste candidat. */
    @Test
    @DisplayName("Initialise le carnet avec des positions puis des candidats")
    void constructorShouldOpenPositionsThenAddCandidates() {
        StrategyBook<PairTradingCalibration> initialized = new StrategyBook<>(
                List.of(position(calibration(Indicator.VIX, Indicator.DXY, 2.0))),
                List.of(candidate(Indicator.VIX, Indicator.DXY, 3.5), candidate(CountryIndex.CAC40, Indicator.DXY, 0.5)));

        assertEquals(1, initialized.getOpenPositions().size());
        assertEquals(1, initialized.getCandidates().size());
        assertEquals(CountryIndex.CAC40, initialized.getCandidates().get(0).getCalibration().dependent());
    }

    @Test
    @DisplayName("Refuse deux positions initiales sur la même relation")
    void constructorShouldRejectDuplicatePositions() {
        List<OpenPosition<PairTradingCalibration>> positions = List.of(
                position(calibration(Indicator.VIX, Indicator.DXY, 2.0)), position(calibration(Indicator.VIX, Indicator.DXY, 3.5)));

        assertThrows(IllegalStateException.class, () -> new StrategyBook<>(positions, List.of()));
    }

    @Test
    @DisplayName("Rejette une liste initiale nulle")
    void constructorShouldRejectNullLists() {
        assertThrows(NullPointerException.class, () -> new StrategyBook<PairTradingCalibration>(null, List.of()));
    }
}
