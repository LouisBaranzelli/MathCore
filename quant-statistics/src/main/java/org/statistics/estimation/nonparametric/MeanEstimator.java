package org.statistics.estimation.nonparametric;

import org.statistics.estimation.ScalarPointEstimate;
import org.statistics.estimation.VectorEstimator;


import org.math.vector.Vector;
import org.statistics.descriptive.DescriptiveStatistics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MeanEstimator implements VectorEstimator {

        private static final Logger log = LoggerFactory.getLogger(MeanEstimator.class);
        private static final String LOG_TAG = "[MEAN ESTIMATOR]";

        @Override
        public ScalarPointEstimate estimate(Vector sample) {
            if (sample == null || sample.size() < 2) {
                log.error("{} invalidArgument reason=sampleTooSmall size={} minimum=2", LOG_TAG, sample == null ? null : sample.size());
                throw new IllegalArgumentException("Sample size must be at least 2.");
            }

            int n = sample.size();
            double mean = DescriptiveStatistics.mean(sample);
            double sampleVariance = DescriptiveStatistics.variance(sample);

            // Variance de l'estimateur (se^2) : Var(Mean) = s^2 / n
            double estimatorVariance = sampleVariance / n;

            log.debug("{} estimateCompleted size={} mean={} estimatorVariance={}", LOG_TAG, n, mean, estimatorVariance);

            return new ScalarPointEstimate(mean, estimatorVariance, n);
        }
}
