package org.statistics.frequentist.estimator.parametric.model.distribution;

import org.statistics.distributions.monovariate.continuous.ChiSquaredDistribution;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.frequentist.estimator.parametric.model.ParametricModel;

/**
 * Modèle paramétrique pour la loi du Chi-deux (Chi-Squared Model).
 * Appartient au module statistique/inférence.
 */
public class ChiSquaredModel implements ParametricModel<ChiSquaredDistribution> {

    private static final Logger log = LoggerFactory.getLogger(ChiSquaredModel.class);
    private static final String LOG_TAG = "[CHI SQUARED MODEL]";

    @Override
    public boolean isValidParameterSet(Vector params) {
        if (params == null || params.size() != 1) {
            log.debug("{} invalidParameters reason=wrongSize expected=1 actual={}", LOG_TAG, params == null ? null : params.size());
            return false;
        }
        double kDouble = params.getValue(0);

        boolean valid = !Double.isNaN(kDouble) && !Double.isInfinite(kDouble)
                && kDouble > 0.0 && kDouble == Math.floor(kDouble);

        if (!valid) {
            log.debug("{} invalidParameters reason=outOfDomain degreesOfFreedom={}", LOG_TAG, kDouble);
        }
        return valid;
    }

    @Override
    public double logLikelihood(double x, Vector params) {
        if (!isValidParameterSet(params)) {
            return Double.NEGATIVE_INFINITY;
        }
        int k = (int) params.getValue(0);
        ChiSquaredDistribution dist = new ChiSquaredDistribution(k);
        double density = dist.density(x);

        if (density <= 0.0) {
            return Double.NEGATIVE_INFINITY;
        }
        return Math.log(density);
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
        double k = theta.getValue(0);
        return 2.0 * k;
    }

    @Override
    public ChiSquaredDistribution createDistribution(Vector params) {
        if (!isValidParameterSet(params)) {
            log.error("{} invalidArgument reason=invalidParameters operation=createDistribution params={}", LOG_TAG, params);
            throw new IllegalArgumentException("Invalid parameter vector for ChiSquaredDistribution: " + params);
        }
        int k = (int) params.getValue(0);
        return new ChiSquaredDistribution(k);
    }
}