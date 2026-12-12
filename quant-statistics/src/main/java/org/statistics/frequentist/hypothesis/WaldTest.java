package org.statistics.frequentist.hypothesis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.distributions.monovariate.continuous.ContinuousDistribution;

/*
 Test pour vérifier un paramètre.Utiliser Likelihood Ratio Test (LRT)pour vérifier plusieurs paramètres
 */

public class WaldTest {
    private static final Logger log = LoggerFactory.getLogger(WaldTest.class);
    private static final String LOG_TAG = "[WALD TEST]";

    private final ContinuousDistribution referenceDistribution;

    public WaldTest(ContinuousDistribution referenceDistribution) {
        if (referenceDistribution == null) {
            log.error("{} invalidArgument reason=nullReferenceDistribution", LOG_TAG);
            throw new IllegalArgumentException("Reference distribution must not be null.");
        }
        this.referenceDistribution = referenceDistribution;
    }

    /**
     * Calcule la statistique de Wald et la p-value associée.
     *
     * @ Estimation ponctuelle du paramètre (\hat{\theta})
     * @ standardError Erreur standard de l'estimation (SE)
     * @ nullValue Valeur du paramètre sous l'hypothèse nulle (\theta_0)
     */

    public HypothesisTestResult test(double estimate, double standardError, double nullValue) {
        if (standardError <= 0.0) {
            log.error("{} invalidArgument reason=nonPositiveStandardError standardError={}", LOG_TAG, standardError);
            throw new IllegalArgumentException("Standard error must be strictly positive.");
        }

        double w = (estimate - nullValue) / standardError;
        double absW = Math.abs(w);

        // p-value pour un test bilatéral
        double pValue = 2.0 * (1.0 - referenceDistribution.cdf(absW));

        log.debug("{} testCompleted estimate={} nullValue={} statistic={} pValue={}", LOG_TAG, estimate, nullValue, w, pValue);
        return new HypothesisTestResult(w, pValue);
    }
}