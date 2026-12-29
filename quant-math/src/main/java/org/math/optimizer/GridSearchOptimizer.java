package org.math.optimizer;

import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.PrimitiveIterator;
import java.util.Random;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.LongStream;

/**
 * Recherche sur grille : évalue des combinaisons de valeurs candidates et garde celle de plus faible perte.
 *
 * Toute la grille est testée si elle contient au plus {@code maxEvaluations} combinaisons. Sinon,
 * {@code maxEvaluations} combinaisons distinctes sont tirées au hasard, de façon reproductible (graine fixe).
 *
 * Limite : le minimum trouvé est celui des combinaisons testées. Sur des données bruitées, il est
 * biaisé vers le bas (surapprentissage) et doit être vérifié sur d'autres données.
 */
public class GridSearchOptimizer {

    private static final Logger log = LoggerFactory.getLogger(GridSearchOptimizer.class);
    private static final String LOG_TAG = "[GRID SEARCH OPTIMIZER]";

    private final int maxEvaluations;
    private final long seed;

    public GridSearchOptimizer(int maxEvaluations, long seed) {
        if (maxEvaluations <= 0) {
            log.error("{} invalidArgument reason=nonPositiveMaxEvaluations maxEvaluations={}", LOG_TAG, maxEvaluations);
            throw new IllegalArgumentException("maxEvaluations must be positive");
        }
        this.maxEvaluations = maxEvaluations;
        this.seed = seed;
    }

    /**
     * Une perte non finie (NaN, infinie) écarte la combinaison. À égalité, la première testée est gardée.
     *
     * @param function   fonction à évaluer, reçoit une combinaison de paramètres
     * @param candidates valeurs à tester, un vecteur par paramètre
     * @param loss       perte à minimiser, calculée sur le résultat de la fonction
     * @return la meilleure combinaison, dans l'ordre de {@code candidates}
     * @throws ConvergenceException si aucune combinaison testée n'a une perte finie
     */
    public <R> Vector optimize(Function<Vector, R> function, List<Vector> candidates, ToDoubleFunction<R> loss) {
        if (candidates.isEmpty()) {
            log.error("{} invalidArgument reason=emptyCandidates", LOG_TAG);
            throw new IllegalArgumentException("At least one parameter is required");
        }
        long gridSize = candidates.stream().mapToLong(Vector::size).reduce(1L, Math::multiplyExact);
        log.trace("{} optimizeStart parameters={} gridSize={} maxEvaluations={}",
                LOG_TAG, candidates.size(), gridSize, maxEvaluations);

        Vector best = null;
        double bestLoss = Double.POSITIVE_INFINITY;
        PrimitiveIterator.OfLong indices = selectIndices(gridSize).iterator();
        while (indices.hasNext()) {
            Vector point = combinationAt(indices.nextLong(), candidates);
            double value = loss.applyAsDouble(function.apply(point));
            log.debug("{} combinationEvaluated point={} loss={}", LOG_TAG, point, value);

            if (!Double.isFinite(value)) {
                log.warn("{} combinationIgnored reason=nonFiniteLoss point={} loss={}", LOG_TAG, point, value);
            } else if (value < bestLoss) {
                best = point;
                bestLoss = value;
            }
        }

        if (best == null) {
            log.error("{} optimizeFailed reason=noFiniteLoss gridSize={}", LOG_TAG, gridSize);
            throw new ConvergenceException("No combination has a finite loss");
        }
        log.info("{} optimizeCompleted best={} loss={} evaluations={} gridSize={}",
                LOG_TAG, best, bestLoss, Math.min(gridSize, maxEvaluations), gridSize);
        return best;
    }

    private LongStream selectIndices(long gridSize) {
        if (gridSize <= maxEvaluations) {
            return LongStream.range(0, gridSize);
        }
        return new Random(seed).longs(0, gridSize).distinct().limit(maxEvaluations);
    }

    /** Lit l'indice comme un nombre dont chaque chiffre désigne la valeur d'un paramètre (le dernier varie le plus vite). */
    private static Vector combinationAt(long index, List<Vector> candidates) {
        double[] point = new double[candidates.size()];
        for (int i = point.length - 1; i >= 0; i--) {
            Vector values = candidates.get(i);
            point[i] = values.getValue((int) (index % values.size()));
            index /= values.size();
        }
        return new ArrayVector(point);
    }
}
