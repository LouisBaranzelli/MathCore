package org.statistics.frequentist.hypothesis.unitroot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link AugmentedDickeyFullerTest}.
 * <p>
 * Références : statsmodels 0.15 {@code adfuller(x, maxlag=p, autolag=None, regression=...)},
 * qui construit la même régression (lignes T − 1 − p, retards fixés).
 * <p>
 * Zones non couvertes : série constante (matrice XᵀX singulière, exception dépendant de
 * {@code Matrix.invert}) ; propriétés de taille et de puissance (demanderaient une simulation Monte-Carlo).
 */
@DisplayName("Test de Dickey-Fuller augmenté")
class AugmentedDickeyFullerTestTest {

    private static final double EPSILON = 1e-8;
    /** Précision de l'Erf de NormalDistribution sur la p-value. */
    private static final double P_VALUE_TOLERANCE = 1e-7;

    /** 40 valeurs d'un AR(1) φ = 0,7 décalé de 3, générées avec numpy (graine 7) et arrondies à 1e-4. */
    private static final double[] REFERENCE_SERIES = {
            3.0000, 3.0012, 3.2996, 2.9356, 2.0643, 1.8904, 1.2316, 1.8223, 3.5158, 2.8689,
            2.2877, 2.9912, 3.3508, 3.3509, 2.3152, 2.4914, 3.3393, 1.8933, 1.7677, 0.2362,
            -0.2242, -1.0987, -0.1042, -0.4404, 0.8630, 1.6609, 1.8757, -0.3038, 0.1487, 0.9556,
            1.6822, 0.5474, 0.8054, 0.4853, 0.4309, 2.2625, 1.6762, 2.0408, 3.2130, 2.5655
    };

    private AugmentedDickeyFullerTest adf;
    private Vector referenceSeries;

    @BeforeEach
    void setUp() {
        adf = new AugmentedDickeyFullerTest();
        referenceSeries = new ArrayVector(REFERENCE_SERIES);
    }

    /** Marche aléatoire s(t) = s(t−1) + ε(t), bruit normal reproductible. */
    private static Vector randomWalk(int size, long seed) {
        Random random = new Random(seed);
        double[] values = new double[size];
        for (int t = 1; t < size; t++) {
            values[t] = values[t - 1] + random.nextGaussian();
        }
        return new ArrayVector(values);
    }

    /** AR(1) s(t) = φ·s(t−1) + ε(t), bruit normal reproductible. */
    private static Vector autoRegressive(int size, double phi, long seed) {
        Random random = new Random(seed);
        double[] values = new double[size];
        for (int t = 1; t < size; t++) {
            values[t] = phi * values[t - 1] + random.nextGaussian();
        }
        return new ArrayVector(values);
    }

    @Nested
    @DisplayName("Valeurs de référence")
    class ReferenceTest {

        /** Exemple à la main : γ̂ = Σ s(t−1)·Δs(t) / Σ s(t−1)² = −2,45 / 9,66. */
        @Test
        @DisplayName("Retrouve γ̂ et τ de l'exemple calculé à la main (sans constante, sans retard)")
        void shouldMatchHandComputedExample() {
            Vector series = new ArrayVector(2.0, 1.5, 1.4, 0.8, 0.9, 0.3);

            AdfResult result = adf.test(series, DeterministicTerms.NONE, 0, 1);

            assertEquals(-2.45 / 9.66, result.gamma(), EPSILON);
            assertEquals(-2.5966665964, result.tau(), EPSILON);
            assertEquals(0.0091216203, result.pValue(), P_VALUE_TOLERANCE);
            assertEquals(5, result.sampleSize());
        }

        @ParameterizedTest(name = "{0}, lags={1}")
        @CsvSource({
                "NONE, 0, -1.4232802129, 0.1442294958, -0.0936698036, 39",
                "CONSTANT, 0, -2.3622505892, 0.1526755048, -0.2540604408, 39",
                "CONSTANT, 2, -2.1073845699, 0.2415556155, -0.2772975008, 37",
                "CONSTANT_AND_TREND, 1, -2.0775754603, 0.5586288720, -0.3012069632, 38"
        })
        @DisplayName("Reproduit statsmodels (tau, p-value, gamma, taille)")
        void shouldMatchStatsmodels(DeterministicTerms terms, int lags, double tau, double pValue,
                                    double gamma, int sampleSize) {
            AdfResult result = adf.test(referenceSeries, terms, lags, 1);

            assertEquals(tau, result.tau(), EPSILON);
            assertEquals(pValue, result.pValue(), P_VALUE_TOLERANCE);
            assertEquals(gamma, result.gamma(), EPSILON);
            assertEquals(sampleSize, result.sampleSize());
        }

        /** Mêmes τ, seuil plus sévère : la p-value d'Engle-Granger (N = 2) est plus grande. */
        @Test
        @DisplayName("Une p-value d'Engle-Granger (N = 2) est plus grande qu'en ADF simple")
        void cointegrationPValueShouldBeLarger() {
            AdfResult single = adf.test(referenceSeries, DeterministicTerms.CONSTANT, 0, 1);
            AdfResult pair = adf.test(referenceSeries, DeterministicTerms.CONSTANT, 0, 2);

            assertEquals(single.tau(), pair.tau(), EPSILON);
            assertTrue(pair.pValue() > single.pValue());
        }
    }

    /** Régression sans constante, loi « constante, N = 2 » : même τ, p-value de la loi fournie. */
    @Test
    @DisplayName("Sépare les termes de la régression de la loi de tau")
    void shouldUseProvidedDistribution() {
        MacKinnonDistribution pair = new MacKinnonDistribution(DeterministicTerms.CONSTANT, 2);

        AdfResult separated = adf.test(referenceSeries, DeterministicTerms.NONE, 0, pair);
        AdfResult plain = adf.test(referenceSeries, DeterministicTerms.NONE, 0, 1);

        assertEquals(plain.tau(), separated.tau(), EPSILON);
        assertEquals(pair.cdf(plain.tau()), separated.pValue(), EPSILON);
    }

    @Nested
    @DisplayName("Comportement sur séries simulées")
    class SimulationTest {

        /** Graine figée : le résultat est déterministe. Une autre graine pourrait rejeter (risque 5 %). */
        @Test
        @DisplayName("Ne rejette pas H0 sur une marche aléatoire")
        void shouldNotRejectOnRandomWalk() {
            AdfResult result = adf.test(randomWalk(500, 42L), DeterministicTerms.CONSTANT, 1, 1);

            assertTrue(result.pValue() > 0.05);
        }

        @Test
        @DisplayName("Rejette H0 sur un AR(1) stationnaire φ = 0,5")
        void shouldRejectOnStationaryAutoRegressive() {
            AdfResult result = adf.test(autoRegressive(500, 0.5, 42L), DeterministicTerms.CONSTANT, 0, 1);

            assertTrue(result.pValue() < 0.01);
        }

        @Test
        @DisplayName("Estime γ proche de φ − 1 = −0,5 sur un AR(1)")
        void gammaShouldApproachPhiMinusOne() {
            AdfResult result = adf.test(autoRegressive(500, 0.5, 42L), DeterministicTerms.CONSTANT, 0, 1);

            assertEquals(-0.5, result.gamma(), 0.1);
        }
    }

    @Nested
    @DisplayName("Validation des arguments")
    class ValidationTest {

        @Test
        @DisplayName("Rejette une série nulle")
        void shouldRejectNullSeries() {
            assertThrows(NullPointerException.class, () -> adf.test(null, DeterministicTerms.CONSTANT, 0, 1));
        }

        @Test
        @DisplayName("Rejette des termes déterministes nuls")
        void shouldRejectNullTerms() {
            assertThrows(NullPointerException.class, () -> adf.test(referenceSeries, null, 0, 1));
        }

        @Test
        @DisplayName("Rejette un nombre de retards négatif")
        void shouldRejectNegativeLags() {
            assertThrows(IllegalArgumentException.class, () -> adf.test(referenceSeries, DeterministicTerms.CONSTANT, -1, 1));
        }

        @Test
        @DisplayName("Rejette une distribution nulle")
        void shouldRejectNullDistribution() {
            assertThrows(NullPointerException.class,
                    () -> adf.test(referenceSeries, DeterministicTerms.NONE, 0, (MacKinnonDistribution) null));
        }

        @Test
        @DisplayName("Rejette un nombre de séries hors de [1, 6]")
        void shouldRejectInvalidSeriesCount() {
            assertThrows(IllegalArgumentException.class, () -> adf.test(referenceSeries, DeterministicTerms.CONSTANT, 0, 7));
        }

        /** T = 5, CONSTANT, 1 retard : 3 lignes pour 3 colonnes, pas de degré de liberté. */
        @Test
        @DisplayName("Rejette une série trop courte pour le nombre de régresseurs")
        void shouldRejectTooShortSeries() {
            Vector shortSeries = new ArrayVector(1.0, 2.0, 1.5, 1.8, 1.2);

            assertThrows(IllegalArgumentException.class, () -> adf.test(shortSeries, DeterministicTerms.CONSTANT, 1, 1));
        }

        @ParameterizedTest(name = "valeur = {0}")
        @CsvSource({"NaN", "Infinity"})
        @DisplayName("Rejette une série contenant une valeur non finie")
        void shouldRejectNonFiniteValue(double value) {
            Vector series = new ArrayVector(1.0, 2.0, value, 1.8, 1.2, 1.4, 1.1);

            assertThrows(IllegalArgumentException.class, () -> adf.test(series, DeterministicTerms.NONE, 0, 1));
        }
    }

    @Nested
    @DisplayName("Demi-vie")
    class HalfLifeTest {

        private AdfResult resultWithGamma(double gamma) {
            AdfResult reference = adf.test(referenceSeries, DeterministicTerms.CONSTANT, 0, 1);
            return new AdfResult(reference.result(), gamma, 0, 39);
        }

        /** φ = 0,95 : HL = ln 0,5 / ln 0,95 ≈ 13,51. */
        @Test
        @DisplayName("Vaut ln(0,5) / ln(1 + γ) pour −1 < γ < 0")
        void halfLifeShouldApplyFormula() {
            assertEquals(Math.log(0.5) / Math.log(0.95), resultWithGamma(-0.05).halfLife(), EPSILON);
        }

        @Test
        @DisplayName("Est infinie si γ ≥ 0 (pas de rappel)")
        void halfLifeShouldBeInfiniteWithoutReversion() {
            assertEquals(Double.POSITIVE_INFINITY, resultWithGamma(0.0).halfLife());
        }

        @Test
        @DisplayName("N'est pas définie si γ ≤ −1 (oscillation)")
        void halfLifeShouldBeNaNWhenOscillating() {
            assertTrue(Double.isNaN(resultWithGamma(-1.2).halfLife()));
        }
    }
}
