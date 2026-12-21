package org.fin.strategies.pairs;

import org.fin.instruments.Indicator;
import org.fin.instruments.Instrument;
import org.fin.strategies.Leg;
import org.fin.strategies.Side;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.timeserie.TimeFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests unitaires de {@link PairTradingCalibration} : validation à la construction
 * et délégation du calcul du spread à {@code HedgeSpread}.
 */
@DisplayName("Calibration de pairs trading")
class PairTradingCalibrationTest {

    private static final double EPSILON = 1e-12;
    private static final long ESTIMATED_AT = 1_700_000_000_000L;

    private Instrument dependent;
    private Instrument hedge;

    @BeforeEach
    void setUp() {
        dependent = Indicator.VIX;
        hedge = Indicator.DXY;
    }

    /** Calibration valide avec un seul paramètre modifié, pour les tests de validation. */
    private PairTradingCalibration calibration(double sigma, double halfLife, double reliability) {
        return new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, 2.0, sigma, halfLife, ESTIMATED_AT, reliability);
    }

    @Test
    @DisplayName("Calcule le spread y − alpha − beta·x")
    void spreadShouldApplyCoefficients() {
        PairTradingCalibration calibration =
                new PairTradingCalibration(dependent, hedge, TimeFrame.D, 1.0, 2.0, 2.0, 10.0, ESTIMATED_AT, 0.8);

        assertEquals(104.0 - 1.0 - 2.0 * 51.0, calibration.spread(104.0, 51.0), EPSILON);
    }

    @Test
    @DisplayName("Calcule le z-score spread / sigma")
    void zScoreShouldDivideBySigma() {
        PairTradingCalibration calibration = calibration(2.0, 10.0, 0.8);

        assertEquals(-2.0, calibration.zScore(96.0, 50.0), EPSILON);
    }

    @Test
    @DisplayName("Expose la fiabilité via Calibration")
    void reliabilityShouldBeExposed() {
        assertEquals(0.8, calibration(2.0, 10.0, 0.8).reliability(), EPSILON);
    }

    @Test
    @DisplayName("Rejette une jambe nulle")
    void constructorShouldRejectNullLeg() {
        assertThrows(NullPointerException.class,
                () -> new PairTradingCalibration(null, hedge, TimeFrame.D, 0.0, 2.0, 1.0, 10.0, ESTIMATED_AT, 0.5));
    }

    @Test
    @DisplayName("Rejette deux jambes identiques")
    void constructorShouldRejectIdenticalLegs() {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingCalibration(dependent, dependent, TimeFrame.D, 0.0, 2.0, 1.0, 10.0, ESTIMATED_AT, 0.5));
    }

    @Test
    @DisplayName("Rejette une unité de temps nulle")
    void shouldRejectNullTimeFrame() {
        assertThrows(NullPointerException.class,
                () -> new PairTradingCalibration(dependent, hedge, null, 0.0, 2.0, 1.0, 10.0, ESTIMATED_AT, 0.5));
    }

    @ParameterizedTest(name = "beta = {0}")
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un beta non fini")
    void constructorShouldRejectNonFiniteBeta(double beta) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, beta, 1.0, 10.0, ESTIMATED_AT, 0.5));
    }

    @ParameterizedTest(name = "sigma = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un sigma nul, négatif ou non fini")
    void constructorShouldRejectInvalidSigma(double sigma) {
        assertThrows(IllegalArgumentException.class, () -> calibration(sigma, 10.0, 0.5));
    }

    /** Une demi-vie nulle, négative ou infinie signifie qu'il n'y a pas de retour à la moyenne. */
    @ParameterizedTest(name = "halfLife = {0}")
    @ValueSource(doubles = {0.0, -3.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette une demi-vie sans retour à la moyenne")
    void constructorShouldRejectInvalidHalfLife(double halfLife) {
        assertThrows(IllegalArgumentException.class, () -> calibration(1.0, halfLife, 0.5));
    }

    @ParameterizedTest(name = "reliability = {0}")
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN})
    @DisplayName("Rejette une fiabilité hors de [0, 1]")
    void constructorShouldRejectReliabilityOutOfRange(double reliability) {
        assertThrows(IllegalArgumentException.class, () -> calibration(1.0, 10.0, reliability));
    }

    @ParameterizedTest(name = "reliability = {0}")
    @ValueSource(doubles = {0.0, 1.0})
    @DisplayName("Accepte les bornes 0 et 1 de la fiabilité")
    void constructorShouldAcceptReliabilityBounds(double reliability) {
        assertEquals(reliability, calibration(1.0, 10.0, reliability).reliability(), EPSILON);
    }

    /** LONG spread = +1 y − β x : avec β &gt; 0 le hedge est vendu, avec β &lt; 0 il est acheté (long des deux jambes). */
    @ParameterizedTest(name = "{0} spread, β = {1} -> dependent {2}, hedge {3} ×{4}")
    @CsvSource({"LONG, 2.0, LONG, SHORT, 2.0", "SHORT, 2.0, SHORT, LONG, 2.0",
            "LONG, -0.5, LONG, LONG, 0.5", "SHORT, -0.5, SHORT, SHORT, 0.5"})
    @DisplayName("Traduit le sens du spread en jambes pondérées")
    void legsShouldFollowSpreadDirectionAndBetaSign(Side direction, double beta, Side dependentSide, Side hedgeSide, double hedgeWeight) {
        PairTradingCalibration calibration =
                new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, beta, 1.0, 10.0, ESTIMATED_AT, 0.8);

        assertEquals(List.of(new Leg(dependent, dependentSide, 1.0), new Leg(hedge, hedgeSide, hedgeWeight)),
                calibration.legs(direction));
    }

    @Test
    @DisplayName("N'a pas de jambe hedge quand β = 0")
    void legsShouldOmitHedgeWhenBetaIsZero() {
        PairTradingCalibration calibration =
                new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, 0.0, 1.0, 10.0, ESTIMATED_AT, 0.8);

        assertEquals(List.of(new Leg(dependent, Side.LONG, 1.0)), calibration.legs(Side.LONG));
    }
}
