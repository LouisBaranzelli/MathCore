package org.statistics.frequentist.estimator.parametric.model.linear;

import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.multivariate.CovarianceMatrix;

/**
 * Résultat immuable d'une régression linéaire simple par moindres carrés ordinaires.
 */
public record SimpleLinearRegressionResult(
        double beta0,
        double beta1,
        double sigma,
        CovarianceMatrix coefficientCovariance,
        Vector residuals,
        double rSquared,
        int sampleSize
) {
    private static final Logger log = LoggerFactory.getLogger(SimpleLinearRegressionResult.class);
    private static final String LOG_TAG = "[SIMPLE LINEAR REGRESSION RESULT]";

    public SimpleLinearRegressionResult {
        if (coefficientCovariance == null) {
            log.error("{} invalidArgument reason=nullCovariance", LOG_TAG);
            throw new IllegalArgumentException("Coefficient covariance matrix must not be null.");
        }
        if (residuals == null) {
            log.error("{} invalidArgument reason=nullResiduals", LOG_TAG);
            throw new IllegalArgumentException("Residuals vector must not be null.");
        }
        if (sampleSize < 3) {
            log.error("{} invalidArgument reason=sampleTooSmall size={} minimum=3", LOG_TAG, sampleSize);
            throw new IllegalArgumentException("Sample size must be at least 3.");
        }
    }

    /**
     * Retourne le vecteur des coefficients de régression [beta_0, beta_1].
     */
    public Vector coefficients() {
        return new ArrayVector(new double[]{beta0, beta1});
    }

    /**
     * Retourne l'erreur standard estimée de l'ordonnée à l'origine beta_0.
     */
    public double beta0StandardError() {
        return Math.sqrt(coefficientCovariance.get(0, 0));
    }

    /**
     * Retourne l'erreur standard estimée de la pente beta_1.
     */
    public double beta1StandardError() {
        return Math.sqrt(coefficientCovariance.get(1, 1));
    }
}