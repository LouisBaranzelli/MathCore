package org.statistics.frequentist.hypothesis.unitroot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link MacKinnonDistribution}.
 * <p>
 * Valeurs de référence calculées avec les formules de statsmodels ({@code mackinnonp}, {@code mackinnoncrit}).
 * Le test de cohérence (p-value d'une valeur critique ≈ son niveau) croise les deux tables
 * indépendantes de MacKinnon : il détecte une erreur de recopie dans l'une ou l'autre.
 * <p>
 * Zones non couvertes : niveaux 1 % et 10 % hors cas CONSTANT N = 1 ; continuité de la p-value
 * à la frontière TAU_STAR (l'approximation de MacKinnon y présente un léger saut).
 */
@DisplayName("Distribution de MacKinnon (statistique de Dickey-Fuller)")
class MacKinnonDistributionTest {

    private static final double EPSILON = 1e-9;
    /** Précision de l'Erf de NormalDistribution (écart observé ~1.5e-8 avec la référence Python math.erf). */
    private static final double CDF_TOLERANCE = 1e-7;
    private static final double LEVEL_TOLERANCE = 1e-3;

    private MacKinnonDistribution adfWithConstant;

    @BeforeEach
    void setUp() {
        adfWithConstant = new MacKinnonDistribution(DeterministicTerms.CONSTANT, 1);
    }

    @Nested
    @DisplayName("P-value")
    class CdfTest {

        /** Valeurs de référence sur les deux branches (queue gauche et reste) pour chaque cas. */
        @ParameterizedTest(name = "{0} N={1} tau={2} -> {3}")
        @CsvSource({
            "NONE, 1, -4.0, 0.0000732691",
            "NONE, 1, -1.0, 0.2881061121",
            "NONE, 2, -4.0, 0.0010892674",
            "NONE, 2, -1.0, 0.7009896573",
            "NONE, 3, -4.0, 0.0064047159",
            "NONE, 3, -1.0, 0.8991455561",
            "NONE, 4, -4.0, 0.0232954678",
            "NONE, 4, -1.0, 0.9683597852",
            "NONE, 5, -4.0, 0.0619143556",
            "NONE, 5, -1.0, 0.9907406907",
            "NONE, 6, -4.0, 0.1309550317",
            "NONE, 6, -1.0, 0.9974599321",
            "CONSTANT, 1, -4.0, 0.0014105113",
            "CONSTANT, 1, -1.0, 0.7532643012",
            "CONSTANT, 2, -4.0, 0.0071813071",
            "CONSTANT, 2, -1.0, 0.9028472260",
            "CONSTANT, 3, -4.0, 0.0246342924",
            "CONSTANT, 3, -1.0, 0.9658031459",
            "CONSTANT, 4, -4.0, 0.0639469304",
            "CONSTANT, 4, -1.0, 0.9889731289",
            "CONSTANT, 5, -4.0, 0.1331593878",
            "CONSTANT, 5, -1.0, 0.9967927850",
            "CONSTANT, 6, -4.0, 0.2347232276",
            "CONSTANT, 6, -1.0, 0.9991354127",
            "CONSTANT_AND_TREND, 1, -4.0, 0.0087937012",
            "CONSTANT_AND_TREND, 1, -1.0, 0.9441147109",
            "CONSTANT_AND_TREND, 2, -4.0, 0.0274395617",
            "CONSTANT_AND_TREND, 2, -1.0, 0.9776929615",
            "CONSTANT_AND_TREND, 3, -4.0, 0.0677798674",
            "CONSTANT_AND_TREND, 3, -1.0, 0.9920270404",
            "CONSTANT_AND_TREND, 4, -4.0, 0.1378424765",
            "CONSTANT_AND_TREND, 4, -1.0, 0.9975357557",
            "CONSTANT_AND_TREND, 5, -4.0, 0.2388991998",
            "CONSTANT_AND_TREND, 5, -1.0, 0.9993074545",
            "CONSTANT_AND_TREND, 6, -4.0, 0.3634710845",
            "CONSTANT_AND_TREND, 6, -1.0, 0.9998217246",
            "NONE, 1, -6.0, 0.0000000094",
            "NONE, 2, -6.0, 0.0000001451",
            "NONE, 3, -6.0, 0.0000012650",
            "NONE, 4, -6.0, 0.0000078369",
            "NONE, 5, -6.0, 0.0000429167",
            "NONE, 6, -6.0, 0.0001624776",
            "CONSTANT, 1, -6.0, 0.0000001666",
            "CONSTANT, 2, -6.0, 0.0000016235",
            "CONSTANT, 3, -6.0, 0.0000083621",
            "CONSTANT, 4, -6.0, 0.0000388217",
            "CONSTANT, 5, -6.0, 0.0001664334",
            "CONSTANT, 6, -6.0, 0.0005941368",
            "CONSTANT_AND_TREND, 1, -6.0, 0.0000021969",
            "CONSTANT_AND_TREND, 2, -6.0, 0.0000095709",
            "CONSTANT_AND_TREND, 3, -6.0, 0.0000426194",
            "CONSTANT_AND_TREND, 4, -6.0, 0.0001706541",
            "CONSTANT_AND_TREND, 5, -6.0, 0.0005827159",
            "CONSTANT_AND_TREND, 6, -6.0, 0.0017262258"
        })
        @DisplayName("Reproduit les p-values de référence")
        void cdfShouldMatchReference(DeterministicTerms terms, int seriesCount, double tau, double expected) {
            MacKinnonDistribution distribution = new MacKinnonDistribution(terms, seriesCount);

            assertEquals(expected, distribution.cdf(tau), CDF_TOLERANCE);
        }

        @Test
        @DisplayName("Vaut 0 sous la borne inférieure tabulée")
        void cdfShouldBeZeroBelowMinimum() {
            assertEquals(0.0, adfWithConstant.cdf(-30.0), 0.0);
        }

        @Test
        @DisplayName("Vaut 1 au-dessus de la borne supérieure tabulée")
        void cdfShouldBeOneAboveMaximum() {
            assertEquals(1.0, adfWithConstant.cdf(3.0), 0.0);
        }

        /** Sans constante et N = 1, la borne supérieure est infinie : la p-value reste < 1. */
        @Test
        @DisplayName("Sans constante et N = 1, reste strictement inférieure à 1 pour un tau positif")
        void cdfWithoutConstantShouldStayBelowOne() {
            MacKinnonDistribution distribution = new MacKinnonDistribution(DeterministicTerms.NONE, 1);

            assertTrue(distribution.cdf(3.0) < 1.0);
        }

        @Test
        @DisplayName("Est croissante en tau")
        void cdfShouldIncreaseWithTau() {
            assertTrue(adfWithConstant.cdf(-4.0) < adfWithConstant.cdf(-3.0));
            assertTrue(adfWithConstant.cdf(-3.0) < adfWithConstant.cdf(-2.0));
            assertTrue(adfWithConstant.cdf(-2.0) < adfWithConstant.cdf(0.0));
        }

        @Test
        @DisplayName("Rejette un tau NaN")
        void cdfShouldRejectNaN() {
            assertThrows(IllegalArgumentException.class, () -> adfWithConstant.cdf(Double.NaN));
        }
    }

    @Nested
    @DisplayName("Valeurs critiques")
    class CriticalValueTest {

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({
                "ONE_PERCENT, -3.43035",
                "FIVE_PERCENT, -2.86154",
                "TEN_PERCENT, -2.56677"
        })
        @DisplayName("Renvoie les valeurs asymptotiques de l'ADF avec constante")
        void asymptoticCriticalValuesShouldMatchTable(CriticalLevel level, double expected) {
            assertEquals(expected, adfWithConstant.criticalValue(level), EPSILON);
        }

        /** c(T) = β∞ + β1/T + β2/T² + β3/T³, référence statsmodels pour T = 250. */
        @Test
        @DisplayName("Corrige la valeur critique pour un échantillon fini")
        void finiteSampleCriticalValueShouldMatchReference() {
            assertEquals(-2.873172, adfWithConstant.criticalValue(CriticalLevel.FIVE_PERCENT, 250), 1e-6);
        }

        /** Cas Engle-Granger d'une paire : N = 2 avec constante. */
        @Test
        @DisplayName("Renvoie la valeur critique d'Engle-Granger pour une paire")
        void engleGrangerCriticalValueShouldMatchReference() {
            MacKinnonDistribution pair = new MacKinnonDistribution(DeterministicTerms.CONSTANT, 2);

            assertEquals(-3.360680, pair.criticalValue(CriticalLevel.FIVE_PERCENT, 250), 1e-6);
        }

        /** La p-value d'une valeur critique asymptotique doit retrouver son niveau : croise les deux tables. */
        @ParameterizedTest(name = "{0} N={1}")
        @CsvSource({
                "NONE, 1",
                "CONSTANT, 1", "CONSTANT, 2", "CONSTANT, 3", "CONSTANT, 4", "CONSTANT, 5", "CONSTANT, 6",
                "CONSTANT_AND_TREND, 1", "CONSTANT_AND_TREND, 2", "CONSTANT_AND_TREND, 3",
                "CONSTANT_AND_TREND, 4", "CONSTANT_AND_TREND, 5", "CONSTANT_AND_TREND, 6"
        })
        @DisplayName("La p-value de la valeur critique à 5 % vaut 5 %")
        void cdfOfCriticalValueShouldMatchLevel(DeterministicTerms terms, int seriesCount) {
            MacKinnonDistribution distribution = new MacKinnonDistribution(terms, seriesCount);

            double critical = distribution.criticalValue(CriticalLevel.FIVE_PERCENT);

            assertEquals(0.05, distribution.cdf(critical), LEVEL_TOLERANCE);
        }

        @ParameterizedTest(name = "N = {0}")
        @ValueSource(ints = {2, 6})
        @DisplayName("Sans constante, refuse N > 1 (non tabulé par MacKinnon)")
        void criticalValueWithoutConstantShouldRejectSeveralSeries(int seriesCount) {
            MacKinnonDistribution distribution = new MacKinnonDistribution(DeterministicTerms.NONE, seriesCount);

            assertThrows(UnsupportedOperationException.class, () -> distribution.criticalValue(CriticalLevel.FIVE_PERCENT));
        }

        @ParameterizedTest(name = "T = {0}")
        @ValueSource(ints = {0, -10})
        @DisplayName("Rejette une taille d'échantillon nulle ou négative")
        void criticalValueShouldRejectNonPositiveSampleSize(int sampleSize) {
            assertThrows(IllegalArgumentException.class,
                    () -> adfWithConstant.criticalValue(CriticalLevel.FIVE_PERCENT, sampleSize));
        }

        @Test
        @DisplayName("Rejette un niveau nul")
        void criticalValueShouldRejectNullLevel() {
            assertThrows(NullPointerException.class, () -> adfWithConstant.criticalValue(null));
        }
    }

    @Nested
    @DisplayName("Construction")
    class ConstructorTest {

        @Test
        @DisplayName("Rejette des termes déterministes nuls")
        void constructorShouldRejectNullTerms() {
            assertThrows(NullPointerException.class, () -> new MacKinnonDistribution(null, 1));
        }

        @ParameterizedTest(name = "N = {0}")
        @ValueSource(ints = {0, -1, 7})
        @DisplayName("Rejette un nombre de séries hors de [1, 6]")
        void constructorShouldRejectSeriesCountOutOfRange(int seriesCount) {
            assertThrows(IllegalArgumentException.class,
                    () -> new MacKinnonDistribution(DeterministicTerms.CONSTANT, seriesCount));
        }
    }
}
