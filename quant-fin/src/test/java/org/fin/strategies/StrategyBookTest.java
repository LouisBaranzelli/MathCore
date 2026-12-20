package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.instruments.Indicator;
import org.fin.strategies.pairs.PairCandidate;
import org.fin.strategies.pairs.PairKey;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.timeserie.TimeFrame;

import java.util.List;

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

    private static PairTradingCalibration calibration(Indicator dependent, Indicator hedge, double beta) {
        return new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, beta, 1.0, 5.0, 0L, 0.8);
    }

    private static PairCandidate candidate(Indicator dependent, Indicator hedge, double beta) {
        return new PairCandidate(calibration(dependent, hedge, beta), 0L);
    }

    private static OpenPosition<PairTradingCalibration> position(PairTradingCalibration calibration) {
        return new OpenPosition<>("p1", "pairs", Side.LONG, Candle.randomCandle(0L), 0L, calibration);
    }

    @Test
    @DisplayName("La clé d'une paire ignore α, β et la date")
    void keyShouldIgnoreEstimatedParameters() {
        assertEquals(new PairKey(Indicator.VIX, Indicator.DXY, TimeFrame.D), calibration(Indicator.VIX, Indicator.DXY, 2.0).key());
        assertEquals(calibration(Indicator.VIX, Indicator.DXY, 2.0).key(), calibration(Indicator.VIX, Indicator.DXY, 3.5).key());
    }

    /** Deux paires partageant le même hedge sont deux relations distinctes. */
    @Test
    @DisplayName("Garde deux paires de même hedge")
    void shouldKeepPairsSharingHedge() {
        book.addCandidate(candidate(Indicator.VIX, Indicator.DXY, 2.0));
        book.addCandidate(candidate(Indicator.DXY, Indicator.VIX, 0.5));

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
}
