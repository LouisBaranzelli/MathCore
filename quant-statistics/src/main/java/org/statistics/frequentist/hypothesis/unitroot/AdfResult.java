package org.statistics.frequentist.hypothesis.unitroot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.frequentist.hypothesis.HypothesisTestResult;

/**
 * Résultat d'un test de Dickey-Fuller augmenté.
 *
 * @param result     statistique τ = γ̂ / se(γ̂) et p-value MacKinnon (H0 : racine unitaire)
 * @param gamma      γ̂ = φ̂ − 1, coefficient de s(t−1) dans la régression sur Δs(t)
 * @param lags       nombre de retards Δs(t−i) inclus
 * @param sampleSize nombre de lignes de la régression (T − 1 − lags)
 */
public record AdfResult(HypothesisTestResult result, double gamma, int lags, int sampleSize) {

    private static final Logger log = LoggerFactory.getLogger(AdfResult.class);
    private static final String LOG_TAG = "[ADF RESULT]";

    public AdfResult {
        if (result == null) {
            log.error("{} invalidArgument reason=nullResult", LOG_TAG);
            throw new NullPointerException("result must not be null");
        }
        if (lags < 0) {
            log.error("{} invalidArgument reason=negativeLags lags={}", LOG_TAG, lags);
            throw new IllegalArgumentException("lags must be non-negative");
        }
        if (sampleSize <= 0) {
            log.error("{} invalidArgument reason=nonPositiveSampleSize sampleSize={}", LOG_TAG, sampleSize);
            throw new IllegalArgumentException("sampleSize must be strictly positive");
        }
    }

    /** Statistique τ. */
    public double tau() {
        return result.testStatistic();
    }

    /** P-value MacKinnon : probabilité d'un τ au moins aussi négatif sous H0. */
    public double pValue() {
        return result.pValue();
    }

    /**
     * Demi-vie du retour à la moyenne, en pas de temps : −ln 2 / ln(1 + γ̂).
     * Exacte pour lags = 0, approximation sinon (ignore la dynamique de court terme).
     * {@code +∞} si γ̂ ≥ 0 (pas de rappel), {@code NaN} si γ̂ ≤ −1 (oscillation, pas un retour progressif).
     */
    public double halfLife() {
        if (gamma >= 0.0) {
            return Double.POSITIVE_INFINITY;
        }
        if (gamma <= -1.0) {
            return Double.NaN;
        }
        return -Math.log(2.0) / Math.log1p(gamma);
    }
}
