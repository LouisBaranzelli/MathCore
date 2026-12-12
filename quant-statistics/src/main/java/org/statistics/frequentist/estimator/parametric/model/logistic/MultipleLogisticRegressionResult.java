package org.statistics.frequentist.estimator.parametric.model.logistic;

import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.multivariate.CovarianceMatrix;

/**
 * Résultat immuable d'une régression logistique multiple estimée par maximum de vraisemblance (IRLS).
 */
public record MultipleLogisticRegressionResult(
        Vector coefficients,
        double logLikelihood,
        CovarianceMatrix asymptoticCovariance,
        Vector fittedProbabilities,
        int iterations,
        boolean converged
) {
    private static final Logger log = LoggerFactory.getLogger(MultipleLogisticRegressionResult.class);
    private static final String LOG_TAG = "[MULTIPLE LOGISTIC REGRESSION RESULT]";

    public MultipleLogisticRegressionResult {
        if (coefficients == null) {
            log.error("{} invalidArgument reason=nullCoefficients", LOG_TAG);
            throw new IllegalArgumentException("Coefficients vector must not be null.");
        }
        if (asymptoticCovariance == null) {
            log.error("{} invalidArgument reason=nullCovariance", LOG_TAG);
            throw new IllegalArgumentException("Asymptotic covariance matrix must not be null.");
        }
        if (fittedProbabilities == null) {
            log.error("{} invalidArgument reason=nullFittedProbabilities", LOG_TAG);
            throw new IllegalArgumentException("Fitted probabilities vector must not be null.");
        }
        if (coefficients.size() < 1) {
            log.error("{} invalidArgument reason=emptyCoefficients", LOG_TAG);
            throw new IllegalArgumentException("Coefficients vector must contain at least one element.");
        }
        if (iterations < 0) {
            log.error("{} invalidArgument reason=negativeIterations iterations={}", LOG_TAG, iterations);
            throw new IllegalArgumentException("Iterations count must be non-negative.");
        }
    }

    /**
     * Retourne l'erreur standard asymptotique du j-ième coefficient.
     */
    public double standardError(int index) {
        int k = coefficients.size();
        if (index < 0 || index >= k) {
            log.error("{} invalidArgument reason=indexOutOfBounds index={} size={}", LOG_TAG, index, k);
            throw new IllegalArgumentException("Coefficient index out of bounds: " + index);
        }
        double variance = asymptoticCovariance.get(index, index);
        if (variance < 0.0 || Double.isNaN(variance) || Double.isInfinite(variance)) {
            log.error("{} invalidState reason=invalidVariance index={} variance={}", LOG_TAG, index, variance);
            throw new IllegalStateException("Invalid variance at index " + index + ": " + variance);
        }
        return Math.sqrt(variance);
    }
}