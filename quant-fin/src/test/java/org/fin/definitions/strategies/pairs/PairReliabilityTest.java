package org.fin.definitions.strategies.pairs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.math.vector.ArrayVector;
import org.math.vector.SliceVector;
import org.math.vector.Vector;
import org.statistics.frequentist.hypothesis.unitroot.EngleGrangerResult;
import org.statistics.frequentist.hypothesis.unitroot.EngleGrangerTest;
import org.statistics.frequentist.modelselection.InformationCriterion;

import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link PairReliability}, sur les séries de {@code EngleGrangerTestTest} (quant-statistics) :
 * 60 points, estimation sur les 42 premiers, contrôle sur les 18 derniers (le test joue le rôle de l'appelant).
 * x marche aléatoire ; y = 10 + 1,5·x + u avec u AR(1) φ = 0,5 (cointégrée) ; yr indépendante de x.
 * <p>
 * Zone non couverte : pas de référence externe pour le score (heuristique propre au projet) ;
 * on vérifie les filtres et les bornes, pas une valeur exacte.
 */
@DisplayName("Fiabilité d'une paire")
class PairReliabilityTest {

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

    private static final int SPLIT = 42;

    private PairReliability reliability;
    private EngleGrangerTest engleGranger;
    private Vector x;
    private Vector cointegrated;
    private Vector independent;

    @BeforeEach
    void setUp() {
        reliability = new PairReliability();
        engleGranger = new EngleGrangerTest();
        x = new ArrayVector(X);
        cointegrated = new ArrayVector(Y_COINTEGRATED);
        independent = new ArrayVector(Y_INDEPENDENT);
    }

    /** Évalue y contre x avec 0 retard sur chaque période, pour un résultat déterministe et lisible. */
    private OptionalDouble evaluate(PairReliability evaluator, Vector y, EngleGrangerResult full) {
        Vector yControl = new SliceVector(y, SPLIT, y.size());
        Vector xControl = new SliceVector(x, SPLIT, x.size());
        EngleGrangerResult estimation = engleGranger.test(new SliceVector(y, 0, SPLIT), new SliceVector(x, 0, SPLIT), 0);
        return evaluator.evaluate(full, estimation, yControl, xControl);
    }

    @Test
    @DisplayName("Donne un score dans ]0, 1] à une paire cointégrée")
    void shouldScoreCointegratedPair() {
        OptionalDouble score = evaluate(reliability, cointegrated, engleGranger.test(cointegrated, x, 0));

        assertTrue(score.isPresent());
        assertTrue(score.getAsDouble() > 0 && score.getAsDouble() <= 1);
    }

    /** Avec 1 retard (choix BIC), γ̂ ≈ −1,001 sur cette paire : demi-vie non définie. */
    @Test
    @DisplayName("Rejette une paire dont la demi-vie n'est pas définie")
    void shouldRejectUndefinedHalfLife() {
        OptionalDouble score = evaluate(reliability, cointegrated, engleGranger.test(cointegrated, x, InformationCriterion.BIC));

        assertFalse(score.isPresent());
    }

    @Test
    @DisplayName("Rejette une paire indépendante")
    void shouldRejectIndependentPair() {
        OptionalDouble score = evaluate(reliability, independent, engleGranger.test(independent, x, 0));

        assertFalse(score.isPresent());
    }

    /** Seul le poids de la vitesse compte : le score vaut min(1, (T / demi-vie) / cible). */
    @Test
    @DisplayName("Avec un seul poids non nul, renvoie cette composante")
    void shouldReturnSingleWeightedComponent() {
        EngleGrangerResult full = engleGranger.test(cointegrated, x, 0);
        PairReliability speedOnly = new PairReliability(1.0, 1000.0, 0.0, 0.0, 1.0);
        double expected = full.adfResult().sampleSize() / full.adfResult().halfLife() / 1000.0;

        assertEquals(expected, evaluate(speedOnly, cointegrated, full).getAsDouble(), 1e-12);
    }

    /** Dérive réalisée vérifiée avec statsmodels : 0,26σ (cointégrée) contre 2,07σ (indépendante). */
    @Test
    @DisplayName("Rejette la paire indépendante par la dérive, garde la cointégrée avec un seuil de 0,5σ")
    void driftShouldSeparatePairs() {
        PairReliability strict = new PairReliability(0.5, 40.0, 0.5, 0.2, 0.3);

        assertTrue(evaluate(strict, cointegrated, engleGranger.test(cointegrated, x, 0)).isPresent());
        assertFalse(evaluate(strict, independent, engleGranger.test(independent, x, 0)).isPresent());
    }

    @Test
    @DisplayName("Rejette des poids tous nuls")
    void shouldRejectAllZeroWeights() {
        assertThrows(IllegalArgumentException.class, () -> new PairReliability(1.0, 40.0, 0.0, 0.0, 0.0));
    }

    @ParameterizedTest(name = "maxDriftSigmas = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette une dérive maximale nulle, négative ou non finie")
    void shouldRejectInvalidMaxDrift(double maxDriftSigmas) {
        assertThrows(IllegalArgumentException.class, () -> new PairReliability(maxDriftSigmas, 40.0, 0.5, 0.2, 0.3));
    }
}
