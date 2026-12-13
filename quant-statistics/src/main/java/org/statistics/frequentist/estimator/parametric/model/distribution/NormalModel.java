package org.statistics.frequentist.estimator.parametric.model.distribution;

import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.distributions.monovariate.continuous.NormalDistribution;
import org.statistics.frequentist.estimator.parametric.model.ParametricModel;

/**
 * Modèle paramétrique pour la loi normale (Gaussienne).
 * Appartient au module statistique/inférence.
 */
public class NormalModel implements ParametricModel<NormalDistribution> {

    private static final Logger log = LoggerFactory.getLogger(NormalModel.class);
    private static final String LOG_TAG = "[NORMAL MODEL]";

    // Constante : 0.5 * ln(2 * PI)
    private static final double HALF_LN_2PI = 0.5 * Math.log(2.0 * Math.PI);

    @Override
    public boolean isValidParameterSet(Vector params) {
        if (params == null || params.size() != 2) {
            log.debug("{} invalidParameters reason=wrongSize expected=2 actual={}", LOG_TAG, params == null ? null : params.size());
            return false;
        }
        double mu = params.getValue(0);
        double sigma = params.getValue(1);

        boolean valid = !Double.isNaN(mu) && !Double.isInfinite(mu)
                && sigma > 0.0 && !Double.isNaN(sigma) && !Double.isInfinite(sigma);

        if (!valid) {
            log.debug("{} invalidParameters reason=outOfDomain mu={} sigma={}", LOG_TAG, mu, sigma);
        }
        return valid;
    }

    @Override
    public double logLikelihood(double x, Vector params) {
        if (!isValidParameterSet(params)) {
            return Double.NEGATIVE_INFINITY;
        }
        double mu = params.getValue(0);
        double sigma = params.getValue(1);

        double z = (x - mu) / sigma;
        // ln(pdf) = -ln(sigma) - 0.5*ln(2*pi) - 0.5*z^2
        return -Math.log(sigma) - HALF_LN_2PI - 0.5 * z * z;
    }

    @Override
    public double mean(Vector theta) {
        if (!isValidParameterSet(theta)) {
            log.error("{} invalidArgument reason=invalidParameters operation=mean theta={}", LOG_TAG, theta);
            throw new IllegalArgumentException("Invalid parameters for mean calculation.");
        }
        return theta.getValue(0);
    }

    @Override
    public double variance(Vector theta) {
        if (!isValidParameterSet(theta)) {
            log.error("{} invalidArgument reason=invalidParameters operation=variance theta={}", LOG_TAG, theta);
            throw new IllegalArgumentException("Invalid parameters for variance calculation.");
        }
        double sigma = theta.getValue(1);
        return sigma * sigma;
    }

    @Override
    public NormalDistribution createDistribution(Vector params) {
        if (!isValidParameterSet(params)) {
            log.error("{} invalidArgument reason=invalidParameters operation=createDistribution params={}", LOG_TAG, params);
            throw new IllegalArgumentException("Invalid parameter vector for NormalDistribution: " + params);
        }
        return new NormalDistribution(params.getValue(0), params.getValue(1));
    }
}