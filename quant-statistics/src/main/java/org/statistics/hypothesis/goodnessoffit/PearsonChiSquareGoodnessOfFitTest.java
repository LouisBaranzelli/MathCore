package org.statistics.hypothesis.goodnessoffit;

import org.statistics.distributions.univariate.continuous.ChiSquaredDistribution;
import org.statistics.sample.CategoricalMultinomialData;
import org.statistics.distributions.univariate.discrete.CategoricalProbabilityDistribution;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.math.common.PerformanceMonitor;

import java.util.LinkedHashMap;
import java.util.Map;

public class PearsonChiSquareGoodnessOfFitTest {

    private static final Logger log = LoggerFactory.getLogger(PearsonChiSquareGoodnessOfFitTest.class);
    private static final String LOG_TAG = "[PEARSON CHI SQUARE TEST]";

    /**
     * Exécute le test du Chi-deux de Pearson.
     *
     * @param observedData              Données multinomiales observées
     * @param theoreticalDist           Distribution de probabilité théorique
     * @param estimatedParametersCount  Nombre de paramètres estimés à partir de l'échantillon (m)
     */
    public GoodnessOfFitResult evaluate(CategoricalMultinomialData observedData,
                                        CategoricalProbabilityDistribution theoreticalDist,
                                        int estimatedParametersCount) {


        return PerformanceMonitor.measure(log, LOG_TAG, "goodnessOfFitTest", () -> {

            if (observedData == null || theoreticalDist == null) {
                log.error("{} invalidArgument reason=nullInput", LOG_TAG);
                throw new IllegalArgumentException("Observed data and theoretical distribution cannot be null.");
            }

            if (estimatedParametersCount < 0) {
                log.error("{} invalidArgument reason=negativeEstimatedParametersCount estimatedParametersCount={}", LOG_TAG, estimatedParametersCount);
                throw new IllegalArgumentException("Estimated parameters count must be non-negative.");
            }

            int k = observedData.getCategoriesCount();
            int degreesOfFreedom = k - 1 - estimatedParametersCount;

            if (degreesOfFreedom <= 0) {
                log.error("{} invalidArgument reason=nonPositiveDegreesOfFreedom categories={} estimatedParametersCount={}", LOG_TAG, k, estimatedParametersCount);
                throw new IllegalStateException("Degrees of freedom must be strictly positive (K - 1 - m > 0).");
            }

            int n = observedData.getTotalCount();
            double chiSquareStat = 0.0;
            Map<String, Double> contributions = new LinkedHashMap<>();

            log.trace("{} goodnessOfFitTestStart categories={} size={} estimatedParametersCount={}", LOG_TAG, k, n, estimatedParametersCount);

            for (Map.Entry<String, Integer> entry : observedData.getCountsByCategory().entrySet()) {
                String category = entry.getKey();
                int observedCount = entry.getValue();
                double p0 = theoreticalDist.getProbability(category);

                double expectedCount = n * p0;

                if (expectedCount < 5.0) {
                    log.warn("{} lowExpectedFrequency category={} expected={} threshold=5", LOG_TAG, category, expectedCount);
                }

                if (expectedCount == 0.0) {
                    log.error("{} invalidArgument reason=zeroExpectedCount category={}", LOG_TAG, category);
                    throw new ArithmeticException("Expected count cannot be zero for category: " + category);
                }

                double diff = observedCount - expectedCount;
                double contribution = (diff * diff) / expectedCount;

                contributions.put(category, contribution);
                chiSquareStat += contribution;
            }

            ChiSquaredDistribution chiSqDist = new ChiSquaredDistribution(degreesOfFreedom);

            double pValue = 1.0 - chiSqDist.cdf(chiSquareStat);

            log.debug("{} goodnessOfFitTestCompleted statistic={} degreesOfFreedom={} pValue={}", LOG_TAG, chiSquareStat, degreesOfFreedom, pValue);

            return new GoodnessOfFitResult(n, chiSquareStat, degreesOfFreedom, pValue, contributions);


        });
    }

    /**
     * Surcharge pour le cas standard où les paramètres (theoreticalDist) sont  fixés a priori (m = 0),
     * c a d: créer des categorie sur la base des observedData pour definir une distribution et apres
     * définir des categories
     */
    public GoodnessOfFitResult evaluate(CategoricalMultinomialData observedData,
                                        CategoricalProbabilityDistribution theoreticalDist) {
        return evaluate(observedData, theoreticalDist, 0);
    }
}