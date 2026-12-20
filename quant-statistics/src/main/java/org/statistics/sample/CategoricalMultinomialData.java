package org.statistics.sample;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Représente des données multinomiales catégorisées (ex: classes de notation, intervalles).
 * Appartient au module statistique/inférence.
 */
public class CategoricalMultinomialData {

    private static final Logger log = LoggerFactory.getLogger(CategoricalMultinomialData.class);
    private static final String LOG_TAG = "[CATEGORICAL MULTINOMIAL DATA]";

    // LinkedHashMap pour préserver l'ordre strict des catégories
    private final Map<String, Integer> countsByCategory;
    private final int totalCount;

    public CategoricalMultinomialData(Map<String, Integer> countsByCategory) {
        if (countsByCategory == null || countsByCategory.isEmpty()) {
            log.error("{} invalidArgument reason=nullOrEmptyCounts", LOG_TAG);
            throw new IllegalArgumentException("Les données catégorielles ne peuvent pas être nulles ou vides.");
        }

        int sum = 0;
        for (Map.Entry<String, Integer> entry : countsByCategory.entrySet()) {
            int count = entry.getValue();
            if (count < 0) {
                log.error("{} invalidArgument reason=negativeCount category={} count={}", LOG_TAG, entry.getKey(), count);
                throw new IllegalArgumentException("Les comptages par catégorie doivent être positifs ou nuls.");
            }
            sum += count;
        }

        if (sum == 0) {
            log.error("{} invalidArgument reason=zeroTotalCount", LOG_TAG);
            throw new IllegalArgumentException("Le nombre total d'observations (n) doit être strictement positif.");
        }

        this.countsByCategory = new LinkedHashMap<>(countsByCategory);
        this.totalCount = sum;
        log.debug("{} constructorCompleted categories={} totalCount={}", LOG_TAG, this.countsByCategory.size(), totalCount);
    }

    public int getCount(String category) {
        if (!countsByCategory.containsKey(category)) {
            log.error("{} invalidArgument reason=unknownCategory category={}", LOG_TAG, category);
            throw new IllegalArgumentException("Catégorie inconnue : " + category);
        }
        return countsByCategory.get(category);
    }

    public Map<String, Integer> getCountsByCategory() {
        return Collections.unmodifiableMap(countsByCategory);
    }

    public int getCategoriesCount() {
        return countsByCategory.size();
    }

    public int getTotalCount() {
        return totalCount;
    }
}