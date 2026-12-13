package org.statistics.frequentist.hypothesis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public record HypothesisTestResult(
        double testStatistic,
        double pValue
) {
    private static final Logger log = LoggerFactory.getLogger(HypothesisTestResult.class);
    private static final String LOG_TAG = "[HYPOTHESIS TEST RESULT]";

    public HypothesisTestResult {
        if (Double.isNaN(testStatistic) || Double.isNaN(pValue)) {
            log.error("{} invalidArgument reason=nanResult testStatistic={} pValue={}", LOG_TAG, testStatistic, pValue);
            throw new IllegalArgumentException("Test results cannot be NaN.");
        }
        if (pValue < 0.0 || pValue > 1.0) {
            log.error("{} invalidArgument reason=pValueOutOfRange pValue={}", LOG_TAG, pValue);
            throw new IllegalArgumentException("P-value must be between 0 and 1.");
        }
    }

    public boolean isRejected(double alpha) {
        if (alpha <= 0.0 || alpha >= 1.0) {
            log.error("{} invalidArgument reason=alphaOutOfRange alpha={}", LOG_TAG, alpha);
            throw new IllegalArgumentException("Significance level alpha must be between 0 and 1.");
        }
        return pValue <= alpha;
    }
}