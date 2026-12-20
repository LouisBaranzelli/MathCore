package org.statistics.distributions.univariate.discrete;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Représente une distribution de probabilité théorique sur des catégories discrètes.
 * Appartient au module statistique/inférence.
 */
public class CategoricalProbabilityDistribution {

    private static final Logger log = LoggerFactory.getLogger(CategoricalProbabilityDistribution.class);
    private static final String LOG_TAG = "[CATEGORICAL PROBABILITY DISTRIBUTION]";

    private final Map<String, Double> probabilitiesByCategory;

    public CategoricalProbabilityDistribution(Map<String, Double> probabilitiesByCategory) {
        if (probabilitiesByCategory == null || probabilitiesByCategory.isEmpty()) {
            log.error("{} invalidArgument reason=nullOrEmptyProbabilities", LOG_TAG);
            throw new IllegalArgumentException("Theoretical probabilities map cannot be null or empty.");
        }

        double sum = 0.0;
        for (Map.Entry<String, Double> entry : probabilitiesByCategory.entrySet()) {
            double p = entry.getValue();
            if (p < 0.0 || p > 1.0) {
                log.error("{} invalidArgument reason=probabilityOutOfRange category={} p={}", LOG_TAG, entry.getKey(), p);
                throw new IllegalArgumentException("Probabilities must be between 0.0 and 1.0.");
            }
            sum += p;
        }

        if (Math.abs(sum - 1.0) > 1e-6) {
            log.error("{} invalidArgument reason=probabilitiesNotSummingToOne sum={}", LOG_TAG, sum);
            throw new IllegalArgumentException("Theoretical probabilities must sum to 1.0.");
        }

        this.probabilitiesByCategory = new LinkedHashMap<>(probabilitiesByCategory);
        log.debug("{} constructorCompleted categories={}", LOG_TAG, this.probabilitiesByCategory.size());
    }

    public double getProbability(String category) {
        if (!probabilitiesByCategory.containsKey(category)) {
            log.error("{} invalidArgument reason=unknownCategory category={}", LOG_TAG, category);
            throw new IllegalArgumentException("Unknown category: " + category);
        }
        return probabilitiesByCategory.get(category);
    }

    public Map<String, Double> getProbabilitiesByCategory() {
        return Collections.unmodifiableMap(probabilitiesByCategory);
    }
}