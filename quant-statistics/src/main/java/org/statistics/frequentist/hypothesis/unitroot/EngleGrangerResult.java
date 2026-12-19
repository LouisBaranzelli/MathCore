package org.statistics.frequentist.hypothesis.unitroot;

import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Résultat du test de cointégration d'Engle-Granger sur y = alpha + beta·x + u.
 *
 * @param alpha     ordonnée à l'origine OLS
 * @param beta      coefficient de cointégration (ratio de couverture en pairs trading)
 * @param sigma     écart-type des résidus, √(SSR / (n − 2))
 * @param residuals résidus u = y − alpha − beta·x, de moyenne nulle (le spread sur la fenêtre)
 * @param adfResult       ADF sur les résidus ; sa p-value suit la loi de cointégration (MacKinnon, N = 2)
 */
public record EngleGrangerResult(double alpha, double beta, double sigma, Vector residuals, AdfResult adfResult) {

    private static final Logger log = LoggerFactory.getLogger(EngleGrangerResult.class);
    private static final String LOG_TAG = "[ENGLE GRANGER RESULT]";

    public EngleGrangerResult {
        if (residuals == null || adfResult == null) {
            log.error("{} invalidArgument reason=nullComponent", LOG_TAG);
            throw new NullPointerException("residuals and adfResult must not be null");
        }
    }

    /** P-value du test : faible = cointégration (H0 : pas de cointégration). */
    public double pValue() {
        return adfResult.pValue();
    }

    /** Vrai si H0 (pas de cointégration) est rejetée au seuil {@code significance}. */
    public boolean isCointegrated(double significance) {
        return adfResult.result().isRejected(significance);
    }
}
