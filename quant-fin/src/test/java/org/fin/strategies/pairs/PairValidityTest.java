package org.fin.strategies.pairs;

import org.fin.instruments.Indicator;
import org.fin.strategies.Validity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.timeserie.TimeFrame;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests de {@link PairValidity} avec α = 0, β = 1, σ = 1 et une demi-vie de 5 bougies :
 * le spread vaut y − x et se lit directement en σ. x est constant à 100, y = 100 + spread.
 * Défauts : zStop 4, péremption 10 demi-vies (50 bougies), score de dérive &lt; 3 évalué dès 2 demi-vies (10 bougies).
 * Demi-vie 5 : φ = 2^(−1/5) ≈ 0,87 ; sur 10 bougies, le bruit attendu de la moyenne vaut ≈ 0,82σ.
 */
@DisplayName("Validité d'une calibration de paire")
class PairValidityTest {

    private PairTradingCalibration calibration;
    private PairValidity validity;

    @BeforeEach
    void setUp() {
        calibration = new PairTradingCalibration(Indicator.VIX, Indicator.DXY, TimeFrame.D, 0.0, 1.0, 1.0, 5.0, 0L, 0.8);
        validity = new PairValidity();
    }

    @ParameterizedTest(name = "dernier spread = {0}")
    @ValueSource(doubles = {4.0, -4.0, 6.5})
    @DisplayName("Invalide dès que |z| du dernier spread atteint zStop")
    void shouldInvalidateOnBreakdown(double lastSpread) {
        assertEquals(Validity.BREAKDOWN, validity.validity(calibration, y(0.5, -0.3, lastSpread), x(3)));
    }

    @Test
    @DisplayName("Reste valide juste sous zStop")
    void shouldStayValidBelowZStop() {
        assertEquals(Validity.VALID, validity.validity(calibration, y(0.5, -0.3, 3.9), x(3)));
    }

    /** 50 bougies = 10 demi-vies : encore valide ; spread alterné ±0,5, sans dérive. */
    @Test
    @DisplayName("Reste valide à l'âge maximal")
    void shouldStayValidAtMaxAge() {
        assertEquals(Validity.VALID, validity.validity(calibration, y(alternating(50)), x(50)));
    }

    @Test
    @DisplayName("Invalide une calibration périmée")
    void shouldInvalidateWhenExpired() {
        assertEquals(Validity.EXPIRED, validity.validity(calibration, y(alternating(51)), x(51)));
    }

    /** 10 bougies à +3σ : score ≈ 3,7 ≥ 3, alors que |z| reste sous 4. */
    @Test
    @DisplayName("Invalide un spread qui dérive depuis la calibration")
    void shouldInvalidateOnDrift() {
        assertEquals(Validity.DRIFT, validity.validity(calibration, y(constant(10, 3.0)), x(10)));
    }

    /** 51 bougies à +4σ : les trois règles échouent. */
    @Test
    @DisplayName("Quand plusieurs règles échouent, la rupture passe avant la péremption et la dérive")
    void shouldReportBreakdownFirst() {
        assertEquals(Validity.BREAKDOWN, validity.validity(calibration, y(constant(51, 4.0)), x(51)));
    }

    /** 51 bougies à +3σ : périmée, et score de dérive au-dessus de 3. */
    @Test
    @DisplayName("Quand la calibration est périmée et a dérivé, la péremption est la cause donnée")
    void shouldReportExpiryBeforeDrift() {
        assertEquals(Validity.EXPIRED, validity.validity(calibration, y(constant(51, 3.0)), x(51)));
    }

    /** 10 bougies à +1,2σ : score ≈ 1,5. Rejeté par l'ancienne règle (seuil fixe 1σ), c'est du bruit pour un AR(1). */
    @Test
    @DisplayName("Tolère sur une fenêtre courte un écart compatible avec l'autocorrélation")
    void shouldTolerateShortWindowDeviation() {
        assertEquals(Validity.VALID, validity.validity(calibration, y(constant(10, 1.2)), x(10)));
    }

    /** Même écart de 1,6σ : score ≈ 2,0 sur 10 bougies, ≈ 3,2 sur 50. Le seuil sur la moyenne se resserre avec m. */
    @Test
    @DisplayName("Tolère un écart persistant sur 10 bougies")
    void shouldToleratePersistentDeviationOnShortWindow() {
        assertEquals(Validity.VALID, validity.validity(calibration, y(constant(10, 1.6)), x(10)));
    }

    @Test
    @DisplayName("Invalide le même écart persistant sur 50 bougies")
    void shouldInvalidatePersistentDeviationOnLongWindow() {
        assertEquals(Validity.DRIFT, validity.validity(calibration, y(constant(50, 1.6)), x(50)));
    }

    /** 9 bougies = 1,8 demi-vie : trop tôt, la dérive n'est pas évaluée même avec un score ≈ 3,5. */
    @Test
    @DisplayName("N'évalue pas la dérive avant la fenêtre minimale")
    void shouldIgnoreDriftBeforeMinimalWindow() {
        assertEquals(Validity.VALID, validity.validity(calibration, y(constant(9, 3.0)), x(9)));
    }

    @Test
    @DisplayName("Reste valide avec une dérive sous le seuil")
    void shouldStayValidWithSmallDrift() {
        assertEquals(Validity.VALID, validity.validity(calibration, y(constant(10, 0.5)), x(10)));
    }

    /** Un seul point : la moyenne vaut le spread, son bruit vaut σ. */
    @Test
    @DisplayName("Le score d'un seul point est |spread| / σ")
    void driftScoreOfSinglePointShouldBeZ() {
        assertEquals(2.0, PairValidity.driftScore(new ArrayVector(2.0), 1.0, 5.0), 1e-12);
    }

    /** Demi-vie quasi nulle : φ ≈ 0, points indépendants, score = |moyenne|·√m / σ. */
    @Test
    @DisplayName("Sans autocorrélation, le score est le t de Student usuel")
    void driftScoreWithoutAutocorrelationShouldBeUsualT() {
        assertEquals(2.0, PairValidity.driftScore(new ArrayVector(1.0, 1.0, 1.0, 1.0), 1.0, 0.01), 1e-9);
    }

    /** m = 1 000 : la somme exacte rejoint l'approximation σ·√((1 + φ) / ((1 − φ)·m)) à 1 % près. */
    @Test
    @DisplayName("Sur une longue fenêtre, le score rejoint l'approximation asymptotique")
    void driftScoreShouldMatchAsymptoticApproximation() {
        double phi = Math.pow(2.0, -1.0 / 5.0);
        double asymptotic = 1.0 / Math.sqrt((1 + phi) / ((1 - phi) * 1_000));

        assertEquals(asymptotic, PairValidity.driftScore(new ArrayVector(constant(1_000, 1.0)), 1.0, 5.0), 0.01 * asymptotic);
    }

    @Test
    @DisplayName("Rejette une calibration nulle")
    void shouldRejectNullCalibration() {
        assertThrows(NullPointerException.class, () -> validity.validity(null, y(0.5), x(1)));
    }

    @Test
    @DisplayName("Rejette des séries de tailles différentes")
    void shouldRejectSizeMismatch() {
        assertThrows(IllegalArgumentException.class, () -> validity.validity(calibration, y(0.5, 0.2), x(1)));
    }

    @ParameterizedTest(name = "zStop={0}, maxAge={1}, maxDrift={2}, minDrift={3}, minRemaining={4}")
    @CsvSource({"0, 10, 1, 2, 2", "4, -1, 1, 2, 2", "4, 10, NaN, 2, 2", "4, 10, 1, Infinity, 2", "4, 10, 1, 2, 0",
            "4, 10, 1, 2, 10"})
    @DisplayName("Rejette un paramètre non strictement positif, non fini, ou une durée restante ≥ âge maximal")
    void shouldRejectInvalidParameters(double zStop, double maxAge, double maxDrift, double minDrift, double minRemaining) {
        assertThrows(IllegalArgumentException.class, () -> new PairValidity(zStop, maxAge, maxDrift, minDrift, minRemaining));
    }

    /** Demi-vie 5, âge maximal 10 demi-vies (50 bougies), 2 demi-vies restantes exigées : entrée possible jusqu'à 40 bougies. */
    @ParameterizedTest(name = "{0} bougies -> {1}")
    @CsvSource({"0, true", "40, true", "41, false", "60, false"})
    @DisplayName("N'autorise l'entrée que s'il reste au moins 2 demi-vies avant péremption")
    void hasTimeToEnterShouldKeepMinimalRemainingLife(int candles, boolean expected) {
        assertEquals(expected, validity.hasTimeToEnter(calibration, candles));
    }

    @Test
    @DisplayName("Rejette un nombre de bougies négatif")
    void hasTimeToEnterShouldRejectNegativeCandles() {
        assertThrows(IllegalArgumentException.class, () -> validity.hasTimeToEnter(calibration, -1));
    }

    private static Vector y(double... spread) {
        return new ArrayVector(Arrays.stream(spread).map(s -> 100.0 + s).toArray());
    }

    private static Vector x(int size) {
        return new ArrayVector(constant(size, 100.0));
    }

    private static double[] constant(int size, double value) {
        double[] values = new double[size];
        Arrays.fill(values, value);
        return values;
    }

    /** +0,5, −0,5, … : moyenne nulle (taille paire), |z| = 0,5. */
    private static double[] alternating(int size) {
        return java.util.stream.IntStream.range(0, size).mapToDouble(i -> i % 2 == 0 ? 0.5 : -0.5).toArray();
    }
}
