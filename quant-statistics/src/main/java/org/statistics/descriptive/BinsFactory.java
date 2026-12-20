package org.statistics.descriptive;

import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.distributions.univariate.continuous.ContinuousDistribution;

public class BinsFactory {
    private static final Logger log = LoggerFactory.getLogger(BinsFactory.class);
    private static final String LOG_TAG = "[BINS FACTORY]";

    public static Vector createEqualProbabilityBins(ContinuousDistribution distribution, int k) {
        log.trace("{} createEqualProbabilityBinsStart distribution={} k={}", LOG_TAG, distribution, k);

        if (k < 2) {
            log.error("{} invalidArgument reason=binCountTooSmall k={}", LOG_TAG, k);
            throw new IllegalArgumentException("Number of bins must be at least 2");
        }

        double[] bounds = new double[k + 1];
        bounds[0] = Double.NEGATIVE_INFINITY;
        bounds[k] = Double.POSITIVE_INFINITY;

        for (int j = 1; j < k; j++) {
            double p = (double) j / k;
            bounds[j] = distribution.inverseCdf(p);
        }

        Vector result = new ArrayVector(bounds);
        log.debug("{} createEqualProbabilityBinsCompleted size={}", LOG_TAG, result.size());
        return result;
    }
}
