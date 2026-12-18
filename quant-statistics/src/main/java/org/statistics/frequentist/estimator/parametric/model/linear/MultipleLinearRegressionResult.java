package org.statistics.frequentist.estimator.parametric.model.linear;

import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.multivariate.CovarianceMatrix;

/**
 * Résultat immuable d'une régression linéaire multiple par moindres carrés ordinaires.
 */
public record MultipleLinearRegressionResult(
        Vector coefficients,
        double sigma,
        CovarianceMatrix coefficientCovariance,
        Vector residuals,
        double rSquared,
        int sampleSize,
        int covariateCount
) {
    private static final Logger log = LoggerFactory.getLogger(MultipleLinearRegressionResult.class);
    private static final String LOG_TAG = "[MULTIPLE LINEAR REGRESSION RESULT]";

    public MultipleLinearRegressionResult {
        if (coefficients == null) {
            log.error("{} invalidArgument reason=nullCoefficients", LOG_TAG);
            throw new IllegalArgumentException("Coefficients vector must not be null.");
        }
        if (coefficientCovariance == null) {
            log.error("{} invalidArgument reason=nullCovariance", LOG_TAG);
            throw new IllegalArgumentException("Coefficient covariance matrix must not be null.");
        }
        if (residuals == null) {
            log.error("{} invalidArgument reason=nullResiduals", LOG_TAG);
            throw new IllegalArgumentException("Residuals vector must not be null.");
        }
        if (covariateCount < 1) {
            log.error("{} invalidArgument reason=noCovariate covariateCount={}", LOG_TAG, covariateCount);
            throw new IllegalArgumentException("Covariate count must be at least 1.");
        }
        if (sampleSize <= covariateCount) {
            log.error("{} invalidArgument reason=sampleTooSmall size={} covariateCount={}", LOG_TAG, sampleSize, covariateCount);
            throw new IllegalArgumentException("Sample size must be strictly greater than covariate count.");
        }
        if (coefficients.size() != covariateCount) {
            log.error("{} invalidArgument reason=sizeMismatch coefficientsSize={} covariateCount={}", LOG_TAG, coefficients.size(), covariateCount);
            throw new IllegalArgumentException("Coefficients size must match covariate count.");
        }
    }

    /**
     * Retourne l'erreur standard estimée du j-ième coefficient de régression.
     */
    public double standardError(int index) {
        if (index < 0 || index >= covariateCount) {
            log.error("{} invalidArgument reason=indexOutOfBounds index={} covariateCount={}", LOG_TAG, index, covariateCount);
            throw new IllegalArgumentException("Coefficient index out of bounds: " + index);
        }
        double variance = coefficientCovariance.get(index, index);
        if (variance < 0.0) {
            log.error("{} invalidState reason=negativeVariance index={} variance={}", LOG_TAG, index, variance);
            throw new IllegalStateException("Negative diagonal variance at index " + index + ": " + variance);
        }
        return Math.sqrt(variance);
    }

    /** Somme des carrés des résidus, SSR = Σ ε̂². */
    public double sumOfSquaredResiduals() {
        double ssr = 0.0;
        for (int i = 0; i < residuals.size(); i++) {
            double residual = residuals.getValue(i);
            ssr += residual * residual;
        }
        return ssr;
    }

    /**
     * Log-vraisemblance maximale sous l'hypothèse d'un bruit gaussien :
     * ln L = −n/2 · (ln(2π) + ln(SSR/n) + 1), avec σ² estimé par SSR/n (MLE, pas SSR/(n − k)).
     */
    public double logLikelihood() {
        double ssr = sumOfSquaredResiduals();
        if (!(ssr > 0)) {
            log.error("{} invalidState reason=nonPositiveSsr ssr={}", LOG_TAG, ssr);
            throw new IllegalStateException("log-likelihood undefined for a perfect fit (SSR = 0)");
        }
        return -0.5 * sampleSize * (Math.log(2.0 * Math.PI) + Math.log(ssr / sampleSize) + 1.0);
    }
}