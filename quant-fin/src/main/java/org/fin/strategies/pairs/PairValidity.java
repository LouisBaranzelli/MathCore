package org.fin.strategies.pairs;

import org.fin.spread.HedgeSpread;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.descriptive.DescriptiveStatistics;

/**
 * Validité d'une calibration déjà établie, sur les seules bougies postérieures à sa date ({@code at}).
 * Ne découpe pas les données : l'appelant fournit les prix observés depuis la calibration.
 * <p>
 * La calibration est invalide dès qu'une règle échoue :
 * <ol>
 *   <li><b>Rupture</b> : |z| du dernier spread ≥ zStop. Un point isolé à ±2σ est normal (c'est un signal
 *       d'entrée), un écart de 4σ est rarement compatible avec le σ calibré.</li>
 *   <li><b>Péremption</b> : plus de maxAgeHalfLives demi-vies écoulées depuis la calibration, il faut recalibrer.</li>
 *   <li><b>Dérive</b> : |moyenne du spread depuis la calibration| / σ ≥ maxDriftSigmas. Détecte un glissement lent
 *       de l'équilibre que |z| rate. Évaluée seulement après minDriftHalfLives demi-vies : sur peu de points
 *       autocorrélés, la moyenne n'est que du bruit (sur un point, elle vaut |z|).</li>
 * </ol>
 * <p>
 * Entrée : {@link #hasTimeToEnter} refuse une entrée s'il reste moins de minRemainingHalfLives demi-vies avant la
 * péremption. La péremption fermant alors la position (sortie INVALIDATED), elle sert de time stop.
 * <p>
 * Pas de test ADF : sur une fenêtre récente courte, sa puissance est trop faible, ne pas rejeter ne prouve rien.
 * Seuils heuristiques, à calibrer par simulation et backtest.
 */
public final class PairValidity {

    private static final Logger log = LoggerFactory.getLogger(PairValidity.class);
    private static final String LOG_TAG = "[PAIR VALIDITY]";

    private final double zStop;
    private final double maxAgeHalfLives;
    private final double maxDriftSigmas;
    private final double minDriftHalfLives;
    private final double minRemainingHalfLives;

    /**
     * Défauts : |z| &lt; 4, au plus 10 demi-vies, dérive &lt; 1σ évaluée après 2 demi-vies, entrée seulement s'il reste
     * au moins 2 demi-vies (temps espéré pour passer de 2σ à 0,5σ : log2(2 / 0,5) = 2 demi-vies).
     */
    public PairValidity() {
        this(4.0, 10.0, 1.0, 2.0, 2.0);
    }

    /**
     * @param zStop             |z| du dernier spread à partir duquel la relation est jugée rompue (&gt; 0,
     *                          à choisir nettement au-dessus du seuil d'entrée)
     * @param maxAgeHalfLives   âge maximal de la calibration, en demi-vies (&gt; 0)
     * @param maxDriftSigmas    dérive moyenne du spread, en σ, à partir de laquelle la relation est rejetée (&gt; 0)
     * @param minDriftHalfLives nombre de demi-vies écoulées avant d'évaluer la dérive (&gt; 0)
     * @param minRemainingHalfLives durée de vie restante minimale pour entrer, en demi-vies (&gt; 0, &lt; maxAgeHalfLives)
     */
    public PairValidity(double zStop, double maxAgeHalfLives, double maxDriftSigmas, double minDriftHalfLives,
                        double minRemainingHalfLives) {
        requirePositive(zStop, "zStop");
        requirePositive(maxAgeHalfLives, "maxAgeHalfLives");
        requirePositive(maxDriftSigmas, "maxDriftSigmas");
        requirePositive(minDriftHalfLives, "minDriftHalfLives");
        requirePositive(minRemainingHalfLives, "minRemainingHalfLives");
        if (!(minRemainingHalfLives < maxAgeHalfLives)) {
            log.error("{} invalidArgument reason=remainingNotBelowMaxAge minRemainingHalfLives={} maxAgeHalfLives={}",
                    LOG_TAG, minRemainingHalfLives, maxAgeHalfLives);
            throw new IllegalArgumentException("minRemainingHalfLives must be below maxAgeHalfLives");
        }
        this.zStop = zStop;
        this.maxAgeHalfLives = maxAgeHalfLives;
        this.maxDriftSigmas = maxDriftSigmas;
        this.minDriftHalfLives = minDriftHalfLives;
        this.minRemainingHalfLives = minRemainingHalfLives;
    }

    /**
     * Vrai si la calibration tient toujours.
     *
     * @param calibration relation à vérifier
     * @param yAfter      prix de la jambe dependent depuis la calibration, dans l'ordre du temps (au moins un)
     * @param xAfter      prix de la jambe hedge aux mêmes instants
     */
    public boolean isValid(PairTradingCalibration calibration, Vector yAfter, Vector xAfter) {
        if (calibration == null) {
            log.error("{} invalidArgument reason=nullCalibration", LOG_TAG);
            throw new NullPointerException("calibration must not be null");
        }
        log.trace("{} isValidStart dependent={} hedge={}", LOG_TAG,
                calibration.dependent().getTicker(), calibration.hedge().getTicker());
        Vector spread = HedgeSpread.values(yAfter, xAfter, calibration.alpha(), calibration.beta());
        int candles = spread.size();

        double z = spread.getValue(candles - 1) / calibration.sigma();
        if (Math.abs(z) >= zStop) {
            log.info("{} calibrationInvalid reason=breakdown z={} zStop={}", LOG_TAG, z, zStop);
            return false;
        }
        double ageHalfLives = candles / calibration.halfLife();
        if (ageHalfLives > maxAgeHalfLives) {
            log.info("{} calibrationInvalid reason=expired ageHalfLives={} maxAgeHalfLives={}",
                    LOG_TAG, ageHalfLives, maxAgeHalfLives);
            return false;
        }
        if (ageHalfLives >= minDriftHalfLives) {
            double drift = Math.abs(DescriptiveStatistics.mean(spread)) / calibration.sigma();
            if (drift >= maxDriftSigmas) {
                log.info("{} calibrationInvalid reason=drift drift={} maxDriftSigmas={}", LOG_TAG, drift, maxDriftSigmas);
                return false;
            }
        }
        log.debug("{} isValidCompleted valid=true z={} ageHalfLives={}", LOG_TAG, z, ageHalfLives);
        return true;
    }

    /**
     * Vrai s'il reste assez de temps avant la péremption pour qu'un trade ouvert maintenant ait le temps de revenir.
     *
     * @param candlesSinceCalibration nombre de bougies écoulées depuis la calibration (≥ 0)
     */
    public boolean hasTimeToEnter(PairTradingCalibration calibration, int candlesSinceCalibration) {
        if (calibration == null) {
            log.error("{} invalidArgument reason=nullCalibration", LOG_TAG);
            throw new NullPointerException("calibration must not be null");
        }
        if (candlesSinceCalibration < 0) {
            log.error("{} invalidArgument reason=negativeCandles candles={}", LOG_TAG, candlesSinceCalibration);
            throw new IllegalArgumentException("candlesSinceCalibration must be non negative");
        }
        return candlesSinceCalibration / calibration.halfLife() + minRemainingHalfLives <= maxAgeHalfLives;
    }

    /** |z| du dernier spread à partir duquel la relation est jugée rompue. */
    public double zStop() {
        return zStop;
    }

    private static void requirePositive(double value, String name) {
        if (!(value > 0) || Double.isInfinite(value)) {
            log.error("{} invalidArgument reason=nonPositive name={} value={}", LOG_TAG, name, value);
            throw new IllegalArgumentException(name + " must be strictly positive and finite");
        }
    }
}
