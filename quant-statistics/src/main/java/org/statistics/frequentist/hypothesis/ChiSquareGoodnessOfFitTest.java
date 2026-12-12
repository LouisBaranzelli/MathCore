package org.statistics.frequentist.hypothesis;

import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.distributions.monovariate.continuous.ChiSquaredDistribution;
import org.statistics.distributions.monovariate.continuous.ContinuousDistribution;
import org.statistics.frequentist.estimator.parametric.mle.ChiSquareTestResult;

import java.util.Arrays;
import java.util.Objects;

/**
 * Chi-Square goodness-of-fit test for parametric models.
 */
public class ChiSquareGoodnessOfFitTest {

    private static final Logger log = LoggerFactory.getLogger(ChiSquareGoodnessOfFitTest.class);
    private static final String LOG_TAG = "[CHI SQUARE GOODNESS OF FIT TEST]";

    private final ContinuousDistribution distribution;
    // utiliser l'implémentation: GoodnessOfFitAnalyzer
    public ChiSquareGoodnessOfFitTest(ContinuousDistribution distribution) {
        this.distribution = Objects.requireNonNull(distribution, "Distribution cannot be null");
    }

    /**
     * Computes the Chi-Square goodness-of-fit test statistic and p-value.
     */
    public ChiSquareTestResult computeStatistic(Vector binBounds, int[] observedCounts, int estimatedParametersCount) {
        log.trace("{} computeStatisticStart binBounds={} observedCounts={} estimatedParametersCount={}",
                LOG_TAG, binBounds, Arrays.toString(observedCounts), estimatedParametersCount);

        int k = observedCounts.length;
        int degreesOfFreedom = k - 1 - estimatedParametersCount;

        validateInputs(binBounds, observedCounts, degreesOfFreedom);

        double totalN = 0;
        for (int count : observedCounts) {
            if (count < 0) {
                log.error("{} invalidArgument reason=negativeCount count={}", LOG_TAG, count);
                throw new IllegalArgumentException("Observed count cannot be negative: " + count);
            }
            totalN += count;
        }
        if (totalN == 0) {
            log.error("{} invalidArgument reason=emptySample", LOG_TAG);
            throw new IllegalArgumentException("Total sample size must be strictly positive");
        }

        double chiSquareStat = 0.0;
        for (int j = 0; j < k; j++) {
            double pJ = distribution.cdf(binBounds.getValue(j + 1)) - distribution.cdf(binBounds.getValue(j));

            if (pJ <= 0.0) {
                log.error("{} invalidArgument reason=nonPositiveBinProbability bin={} probability={}", LOG_TAG, j, pJ);
                throw new IllegalArgumentException("Bin probability must be strictly positive");
            }

            double expected = totalN * pJ;

            if (expected < 5.0) {
                log.warn("{} lowExpectedFrequency bin={} expected={} threshold=5", LOG_TAG, j, expected);
            }

            double diff = observedCounts[j] - expected;
            chiSquareStat += (diff * diff) / expected;
        }

        ChiSquaredDistribution chiSqDist = new ChiSquaredDistribution(degreesOfFreedom);
        double pValue = 1 - chiSqDist.cdf(chiSquareStat);

        ChiSquareTestResult result = new ChiSquareTestResult(chiSquareStat, degreesOfFreedom, pValue);
        log.debug("{} computeStatisticCompleted statistic={} degreesOfFreedom={} pValue={}",
                LOG_TAG, chiSquareStat, degreesOfFreedom, pValue);
        return result;
    }

    private void validateInputs(Vector bounds, int[] counts, int degreesOfFreedom) {

        if (bounds == null || counts == null) {
            log.error("{} invalidArgument reason=nullInput", LOG_TAG);
            throw new IllegalArgumentException("Inputs cannot be null");
        }

        if (bounds.size() != counts.length + 1) {
            log.error("{} invalidArgument reason=boundsCountsMismatch boundsSize={} countsSize={}", LOG_TAG, bounds.size(), counts.length);
            throw new IllegalArgumentException("Bin bounds length must be counts.length + 1");
        }

        if (degreesOfFreedom <= 0) {
            log.error("{} invalidArgument reason=nonPositiveDegreesOfFreedom degreesOfFreedom={}", LOG_TAG, degreesOfFreedom);
            throw new IllegalArgumentException("Insufficient bins for the number of estimated parameters.");
        }

    }
}