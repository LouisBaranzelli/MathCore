package org.statistics.frequentist.hypothesis.unitroot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.statistics.descriptive.DescriptiveStatistics;
import org.statistics.frequentist.modelselection.InformationCriterion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link EngleGrangerTest}.
 * <p>
 * Références : statsmodels 0.15, {@code OLS(y, add_constant(x))} pour alpha, beta, sigma
 * et {@code coint(y, x, trend="c", maxlag=p, autolag=None)} pour τ et la p-value ;
 * {@code coint(y, x, trend="c", autolag="aic"|"bic")} pour le choix automatique des retards.
 * Séries générées avec numpy (graine 11), arrondies à 1e-4 :
 * x marche aléatoire ; y = 10 + 1,5·x + u avec u AR(1) φ = 0,5 (cointégrée) ;
 * yr marche aléatoire indépendante de x (non cointégrée).
 * <p>
 * Zone non couverte : symétrie y/x (régresser x sur y donne une autre statistique, non spécifié ici).
 */
@DisplayName("Test de cointégration d'Engle-Granger")
class EngleGrangerTestTest {

    private static final double EPSILON = 1e-8;
    /** Précision de l'Erf de NormalDistribution sur la p-value. */
    private static final double P_VALUE_TOLERANCE = 1e-7;

    private static final double[] X = {
            50.0342, 51.3939, 52.6187, 52.1084, 51.8104, 51.2830, 51.8527, 51.7967, 52.5435, 50.6962,
            52.2628, 52.1663, 52.8467, 52.7102, 52.3311, 52.7942, 53.6187, 53.4161, 53.2634, 53.9491,
            53.0787, 51.5643, 51.9593, 51.2888, 49.3684, 48.5544, 48.0868, 46.8936, 45.4011, 45.4377,
            46.3350, 46.1018, 45.3583, 45.7432, 46.4605, 46.1605, 46.7051, 47.7480, 47.5411, 46.7275,
            47.0752, 47.3227, 48.4216, 47.1370, 46.4754, 45.6372, 43.9032, 44.0296, 44.5574, 43.8186,
            45.2043, 46.0262, 46.6536, 47.0553, 48.0109, 46.6790, 47.2929, 47.8957, 46.1280, 46.4750
    };

    private static final double[] Y_COINTEGRATED = {
            85.0513, 86.8404, 89.5844, 88.0517, 87.6419, 87.2305, 87.0558, 87.9320, 88.8288, 86.5435,
            88.1220, 89.1995, 90.3503, 89.4274, 89.3097, 90.8576, 93.0524, 89.8627, 90.6475, 91.7649,
            89.9448, 86.5032, 88.7745, 86.0892, 84.1976, 84.2060, 81.2177, 79.5816, 76.4131, 77.5563,
            80.7168, 81.7834, 77.5747, 77.8085, 79.9911, 80.9703, 81.3436, 81.5188, 81.5572, 80.1974,
            80.4621, 80.1742, 82.6148, 81.0046, 79.7696, 78.2624, 74.4732, 74.8674, 77.4541, 75.8463,
            76.4260, 79.6835, 80.8328, 83.1172, 83.3460, 80.2219, 79.5934, 82.4944, 82.0869, 80.3390
    };

    private static final double[] Y_INDEPENDENT = {
            19.3529, 19.9491, 19.1188, 18.8482, 18.4984, 18.6903, 19.7851, 19.8072, 20.7261, 20.3062,
            20.6340, 18.4958, 17.0459, 17.8418, 17.2516, 17.8315, 18.3739, 19.6962, 20.5080, 21.5250,
            21.4133, 20.7150, 19.9835, 19.4954, 18.3656, 17.8182, 17.7256, 17.9772, 17.6383, 15.7146,
            15.6424, 15.8677, 16.9522, 17.5300, 16.8865, 16.1627, 18.1733, 18.9299, 20.7614, 22.8908,
            22.0727, 22.4580, 22.9162, 23.4758, 24.0177, 24.2197, 24.3939, 22.8914, 22.7260, 21.9784,
            22.1044, 21.6369, 22.2554, 23.0745, 23.3832, 23.6994, 23.7923, 23.3445, 23.1800, 22.6844
    };

    private EngleGrangerTest engleGranger;
    private Vector x;
    private Vector cointegrated;
    private Vector independent;

    @BeforeEach
    void setUp() {
        engleGranger = new EngleGrangerTest();
        x = new ArrayVector(X);
        cointegrated = new ArrayVector(Y_COINTEGRATED);
        independent = new ArrayVector(Y_INDEPENDENT);
    }

    @Nested
    @DisplayName("Paire cointégrée")
    class CointegratedTest {

        @Test
        @DisplayName("Estime alpha, beta et sigma comme l'OLS de référence")
        void shouldMatchReferenceRegression() {
            EngleGrangerResult result = engleGranger.test(cointegrated, x, 0);

            assertEquals(7.4898905672, result.alpha(), EPSILON);
            assertEquals(1.5571289502, result.beta(), EPSILON);
            assertEquals(1.0049892529, result.sigma(), EPSILON);
        }

        @ParameterizedTest(name = "lags={0}")
        @CsvSource({
                "0, -6.0007351085, 0.0000016176, 59",
                "1, -6.0538294278, 0.0000012414, 58"
        })
        @DisplayName("Reproduit tau et la p-value de statsmodels coint")
        void shouldMatchReferenceStatistic(int lags, double tau, double pValue, int sampleSize) {
            EngleGrangerResult result = engleGranger.test(cointegrated, x, lags);

            assertEquals(tau, result.adfResult().tau(), EPSILON);
            assertEquals(pValue, result.pValue(), P_VALUE_TOLERANCE);
            assertEquals(sampleSize, result.adfResult().sampleSize());
        }

        @Test
        @DisplayName("Conclut à la cointégration au seuil de 5 %")
        void shouldDetectCointegration() {
            assertTrue(engleGranger.test(cointegrated, x, 0).isCointegrated(0.05));
        }

        /** Les résidus OLS avec constante sont centrés : c'est le spread centré sur 0. */
        @Test
        @DisplayName("Renvoie des résidus de moyenne nulle")
        void residualsShouldBeCentered() {
            Vector residuals = engleGranger.test(cointegrated, x, 0).residuals();

            assertEquals(0.0, DescriptiveStatistics.mean(residuals), 1e-9);
        }
    }

    @Nested
    @DisplayName("Paire non cointégrée")
    class IndependentTest {

        @ParameterizedTest(name = "lags={0}")
        @CsvSource({
                "0, -0.2089405684, -1.3420504967, 0.8166860061",
                "1, -0.2089405684, -1.8310987069, 0.6144970301"
        })
        @DisplayName("Reproduit beta, tau et la p-value de statsmodels")
        void shouldMatchReference(int lags, double beta, double tau, double pValue) {
            EngleGrangerResult result = engleGranger.test(independent, x, lags);

            assertEquals(beta, result.beta(), EPSILON);
            assertEquals(tau, result.adfResult().tau(), EPSILON);
            assertEquals(pValue, result.pValue(), P_VALUE_TOLERANCE);
        }

        @Test
        @DisplayName("Ne conclut pas à la cointégration")
        void shouldNotDetectCointegration() {
            assertFalse(engleGranger.test(independent, x, 0).isCointegrated(0.05));
        }
    }

    @Nested
    @DisplayName("Choix automatique des retards")
    class AutoLagTest {

        /** AIC va jusqu'à p_max = 11 (48 lignes), BIC s'arrête à 1 : même conclusion, τ très différents. */
        @ParameterizedTest(name = "{0}")
        @CsvSource({
                "AIC, 11, -4.714300310886, 0.000532709634, 48",
                "BIC, 1, -6.053829427784, 0.000001241437, 58"
        })
        @DisplayName("Reproduit statsmodels coint(autolag) sur la paire cointégrée")
        void shouldMatchReferenceOnCointegratedPair(InformationCriterion criterion, int lags, double tau,
                                                    double pValue, int sampleSize) {
            EngleGrangerResult result = engleGranger.test(cointegrated, x, criterion);

            assertEquals(lags, result.adfResult().lags());
            assertEquals(tau, result.adfResult().tau(), EPSILON);
            assertEquals(pValue, result.pValue(), P_VALUE_TOLERANCE);
            assertEquals(sampleSize, result.adfResult().sampleSize());
        }

        @Test
        @DisplayName("Reproduit statsmodels coint(autolag=\"aic\") sur la paire indépendante")
        void shouldMatchReferenceOnIndependentPair() {
            EngleGrangerResult result = engleGranger.test(independent, x, InformationCriterion.AIC);

            assertEquals(1, result.adfResult().lags());
            assertEquals(-1.831098706906, result.adfResult().tau(), EPSILON);
            assertFalse(result.isCointegrated(0.05));
        }

        @Test
        @DisplayName("Rejette un critère nul")
        void shouldRejectNullCriterion() {
            assertThrows(NullPointerException.class,
                    () -> engleGranger.test(cointegrated, x, (InformationCriterion) null));
        }
    }

    /** Même τ, loi différente : la p-value d'Engle-Granger est plus grande que celle d'un ADF simple. */
    @Test
    @DisplayName("Utilise des seuils plus sévères qu'un ADF simple sur les mêmes résidus")
    void shouldBeStricterThanPlainAdf() {
        EngleGrangerResult result = engleGranger.test(independent, x, 0);
        AdfResult plain = new AugmentedDickeyFullerTest().test(result.residuals(), DeterministicTerms.NONE, 0, 1);

        assertEquals(plain.tau(), result.adfResult().tau(), EPSILON);
        assertTrue(result.pValue() > plain.pValue());
    }

    @Nested
    @DisplayName("Validation des arguments")
    class ValidationTest {

        @Test
        @DisplayName("Rejette une série y nulle")
        void shouldRejectNullY() {
            assertThrows(NullPointerException.class, () -> engleGranger.test(null, x, 0));
        }

        @Test
        @DisplayName("Rejette une série x nulle")
        void shouldRejectNullX() {
            assertThrows(NullPointerException.class, () -> engleGranger.test(cointegrated, null, 0));
        }

        @Test
        @DisplayName("Rejette des séries de tailles différentes")
        void shouldRejectSizeMismatch() {
            Vector shorter = new ArrayVector(1.0, 2.0, 3.0);

            assertThrows(IllegalArgumentException.class, () -> engleGranger.test(cointegrated, shorter, 0));
        }

        @Test
        @DisplayName("Rejette un nombre de retards négatif")
        void shouldRejectNegativeLags() {
            assertThrows(IllegalArgumentException.class, () -> engleGranger.test(cointegrated, x, -1));
        }
    }
}
