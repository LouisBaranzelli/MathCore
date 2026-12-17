package org.statistics.frequentist.modelselection;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Critères d'information pour choisir entre plusieurs modèles ajustés sur les mêmes données
 * (Wasserman, ch. 13, Model Selection) :
 * <pre>
 * critère = −2·ln L + pénalité·k
 * </pre>
 * ln L : log-vraisemblance maximale ; k : nombre de paramètres estimés ; n : taille d'échantillon.
 * Le premier terme récompense l'ajustement, le second pénalise la complexité.
 * On retient le modèle de critère <b>minimal</b>.
 * <p>
 * Seules les différences entre modèles ont un sens, et seulement à n et données identiques.
 * Compter ou non un paramètre commun à tous les modèles (ex. σ²) décale tous les critères
 * de la même constante : le choix est inchangé.
 */
public enum InformationCriterion {

    /** Akaike : pénalité 2 par paramètre. Vise la meilleure prédiction, tend à surajuster un peu. */
    AIC {
        @Override
        double penaltyPerParameter(int sampleSize) {
            return 2.0;
        }
    },

    /** Schwarz (bayésien) : pénalité ln(n) par paramètre. Plus parcimonieux, consistant quand n → ∞. */
    BIC {
        @Override
        double penaltyPerParameter(int sampleSize) {
            return Math.log(sampleSize);
        }
    };

    private static final Logger log = LoggerFactory.getLogger(InformationCriterion.class);
    private static final String LOG_TAG = "[INFORMATION CRITERION]";
    private static final double LOG_TWO_PI = Math.log(2.0 * Math.PI);

    abstract double penaltyPerParameter(int sampleSize);

    /**
     * Valeur du critère.
     *
     * @param logLikelihood  log-vraisemblance maximale du modèle, finie
     * @param parameterCount nombre de paramètres estimés, ≥ 0
     * @param sampleSize     nombre d'observations, ≥ 1
     */
    public double compute(double logLikelihood, int parameterCount, int sampleSize) {
        if (!Double.isFinite(logLikelihood)) {
            log.error("{} invalidArgument reason=nonFiniteLogLikelihood logLikelihood={}", LOG_TAG, logLikelihood);
            throw new IllegalArgumentException("logLikelihood must be finite");
        }
        if (parameterCount < 0) {
            log.error("{} invalidArgument reason=negativeParameterCount parameterCount={}", LOG_TAG, parameterCount);
            throw new IllegalArgumentException("parameterCount must be non-negative");
        }
        if (sampleSize < 1) {
            log.error("{} invalidArgument reason=nonPositiveSampleSize sampleSize={}", LOG_TAG, sampleSize);
            throw new IllegalArgumentException("sampleSize must be strictly positive");
        }
        return -2.0 * logLikelihood + penaltyPerParameter(sampleSize) * parameterCount;
    }

    /**
     * Log-vraisemblance maximale d'un modèle linéaire à bruit gaussien :
     * ln L = −n/2 · (ln(2π) + ln(SSR/n) + 1).
     * D'où, à une constante près commune à tous les modèles : −2·ln L = n·ln(SSR/n).
     *
     * @param sumOfSquaredResiduals SSR, strictement positive
     * @param sampleSize            nombre d'observations n, ≥ 1
     */
    public static double gaussianLogLikelihood(double sumOfSquaredResiduals, int sampleSize) {
        if (!(sumOfSquaredResiduals > 0) || Double.isInfinite(sumOfSquaredResiduals)) {
            log.error("{} invalidArgument reason=nonPositiveSsr ssr={}", LOG_TAG, sumOfSquaredResiduals);
            throw new IllegalArgumentException("sum of squared residuals must be strictly positive and finite");
        }
        if (sampleSize < 1) {
            log.error("{} invalidArgument reason=nonPositiveSampleSize sampleSize={}", LOG_TAG, sampleSize);
            throw new IllegalArgumentException("sampleSize must be strictly positive");
        }
        return -0.5 * sampleSize * (LOG_TWO_PI + Math.log(sumOfSquaredResiduals / sampleSize) + 1.0);
    }
}
