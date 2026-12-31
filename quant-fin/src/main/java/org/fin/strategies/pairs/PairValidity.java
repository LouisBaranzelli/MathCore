package org.fin.strategies.pairs;

import org.fin.spread.HedgeSpread;
import org.fin.strategies.ExitReason;
import org.fin.strategies.Validity;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.descriptive.DescriptiveStatistics;

/**
 * Validité d'une calibration déjà établie, sur les seules bougies postérieures à sa date ({@code at}).
 * Ne découpe pas les données : l'appelant fournit les prix observés depuis la calibration.
 * <p>
 * La calibration est invalide dès qu'une règle échoue ; la première qui échoue, dans cet ordre, donne la cause :
 * <ol>
 *   <li><b>Rupture</b> : |z| du dernier spread ≥ zStop. Un point isolé à ±2σ est normal (c'est un signal
 *       d'entrée), un écart de 4σ est rarement compatible avec le σ calibré.</li>
 *   <li><b>Péremption</b> : plus de maxAgeHalfLives demi-vies écoulées depuis la calibration, il faut recalibrer.</li>
 *   <li><b>Dérive</b> : |moyenne du spread depuis la calibration| rapportée à son bruit attendu ≥ maxDriftScore
 *       (voir {@link #driftScore}). Détecte un glissement lent de l'équilibre que |z| rate. Le bruit tient compte de
 *       l'autocorrélation : m points d'un AR(1) ne valent que m·(1 − φ)/(1 + φ) points indépendants, un seuil fixe
 *       en σ déclarerait rompues de vraies paires sur une fenêtre courte. Évaluée après minDriftHalfLives demi-vies
 *       (garde-fou).</li>
 * </ol>
 * <p>
 * Entrée : {@link #hasTimeToEnter} refuse une entrée s'il reste moins de minRemainingHalfLives demi-vies avant la
 * péremption. La péremption fermant alors la position (sortie {@link ExitReason#EXPIRED}), elle sert de time stop.
 * <p>
 * Pas de test ADF : sur une fenêtre récente courte, sa puissance est trop faible, ne pas rejeter ne prouve rien.
 * Seuils heuristiques, à calibrer par simulation et backtest.
 */
public final class PairValidity {

    private static final Logger log = LoggerFactory.getLogger(PairValidity.class);
    private static final String LOG_TAG = "[PAIR VALIDITY]";

    /** |z| de rupture par défaut. */
    public static final double DEFAULT_Z_STOP = 4.0;
    /** Score de dérive maximal par défaut, choisi par simulation (voir la PR). */
    public static final double DEFAULT_MAX_DRIFT_SCORE = 3.0;

    private final double zStop;
    private final double maxAgeHalfLives;
    private final double maxDriftScore;
    private final double minDriftHalfLives;
    private final double minRemainingHalfLives;

    /**
     * Défauts : |z| &lt; 4, au plus 10 demi-vies, score de dérive &lt; {@value #DEFAULT_MAX_DRIFT_SCORE} évalué après
     * 2 demi-vies, entrée seulement s'il reste
     * au moins 2 demi-vies (temps espéré pour passer de 2σ à 0,5σ : log2(2 / 0,5) = 2 demi-vies).
     */
    public PairValidity() {
        this(DEFAULT_Z_STOP, DEFAULT_MAX_DRIFT_SCORE);
    }

    /** Les deux stops au choix, le reste par défaut. Voir le constructeur complet. */
    public PairValidity(double zStop, double maxDriftScore) {
        this(zStop, 10.0, maxDriftScore, 2.0, 2.0);
    }

    /**
     * @param zStop             |z| du dernier spread à partir duquel la relation est jugée rompue (&gt; 0,
     *                          à choisir nettement au-dessus du seuil d'entrée)
     * @param maxAgeHalfLives   âge maximal de la calibration, en demi-vies (&gt; 0)
     * @param maxDriftScore     score de dérive ({@link #driftScore}) à partir duquel la relation est rejetée (&gt; 0)
     * @param minDriftHalfLives nombre de demi-vies écoulées avant d'évaluer la dérive (&gt; 0)
     * @param minRemainingHalfLives durée de vie restante minimale pour entrer, en demi-vies (&gt; 0, &lt; maxAgeHalfLives)
     */
    public PairValidity(double zStop, double maxAgeHalfLives, double maxDriftScore, double minDriftHalfLives,
                        double minRemainingHalfLives) {
        requirePositive(zStop, "zStop");
        requirePositive(maxAgeHalfLives, "maxAgeHalfLives");
        requirePositive(maxDriftScore, "maxDriftScore");
        requirePositive(minDriftHalfLives, "minDriftHalfLives");
        requirePositive(minRemainingHalfLives, "minRemainingHalfLives");
        if (!(minRemainingHalfLives < maxAgeHalfLives)) {
            log.error("{} invalidArgument reason=remainingNotBelowMaxAge minRemainingHalfLives={} maxAgeHalfLives={}",
                    LOG_TAG, minRemainingHalfLives, maxAgeHalfLives);
            throw new IllegalArgumentException("minRemainingHalfLives must be below maxAgeHalfLives");
        }
        this.zStop = zStop;
        this.maxAgeHalfLives = maxAgeHalfLives;
        this.maxDriftScore = maxDriftScore;
        this.minDriftHalfLives = minDriftHalfLives;
        this.minRemainingHalfLives = minRemainingHalfLives;
    }

    /**
     * {@link Validity#VALID} si la calibration tient toujours, sinon la première règle qui échoue.
     *
     * @param calibration relation à vérifier
     * @param yAfter      prix de la jambe dependent depuis la calibration, dans l'ordre du temps (au moins un)
     * @param xAfter      prix de la jambe hedge aux mêmes instants
     */
    public Validity validity(PairTradingCalibration calibration, Vector yAfter, Vector xAfter) {
        if (calibration == null) {
            log.error("{} invalidArgument reason=nullCalibration", LOG_TAG);
            throw new NullPointerException("calibration must not be null");
        }
        log.trace("{} validityStart dependent={} hedge={}", LOG_TAG,
                calibration.dependent().getTicker(), calibration.hedge().getTicker());
        Vector spread = HedgeSpread.values(yAfter, xAfter, calibration.alpha(), calibration.beta());
        int candles = spread.size();

        double z = spread.getValue(candles - 1) / calibration.sigma();
        if (Math.abs(z) >= zStop) {
            log.info("{} calibrationInvalid reason={} z={} zStop={}", LOG_TAG, Validity.BREAKDOWN, z, zStop);
            return Validity.BREAKDOWN;
        }
        double ageHalfLives = candles / calibration.halfLife();
        if (ageHalfLives > maxAgeHalfLives) {
            log.info("{} calibrationInvalid reason={} ageHalfLives={} maxAgeHalfLives={}",
                    LOG_TAG, Validity.EXPIRED, ageHalfLives, maxAgeHalfLives);
            return Validity.EXPIRED;
        }
        if (ageHalfLives >= minDriftHalfLives) {
            double drift = driftScore(spread, calibration.sigma(), calibration.halfLife());
            if (drift >= maxDriftScore) {
                log.info("{} calibrationInvalid reason={} driftScore={} maxDriftScore={}", LOG_TAG, Validity.DRIFT, drift, maxDriftScore);
                return Validity.DRIFT;
            }
        }
        log.debug("{} validityCompleted validity={} z={} ageHalfLives={}", LOG_TAG, Validity.VALID, z, ageHalfLives);
        return Validity.VALID;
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

    /**
     * Score de dérive t = |moyenne(spread)| / écart-type attendu de cette moyenne si la relation tient.
     * Le spread est un AR(1) stationnaire d'écart-type σ et de coefficient φ = 2^(−1/demi-vie) ; la moyenne de m
     * points a pour variance (σ² / m)·[1 + 2·Σ_{k=1}^{m−1} (1 − k/m)·φ^k] (somme exacte, valable pour m petit),
     * qui tend vers (σ² / m)·(1 + φ)/(1 − φ). Sous l'hypothèse « la relation tient », t suit à peu près |N(0, 1)|.
     *
     * @param spread    spread observé depuis la calibration (au moins un point)
     * @param sigma     écart-type du spread (calibration)
     * @param halfLife  demi-vie du spread, en bougies (&gt; 0)
     */
    static double driftScore(Vector spread, double sigma, double halfLife) {
        int m = spread.size();
        double phi = Math.pow(2.0, -1.0 / halfLife);
        double inflation = 1.0;
        double phiPower = 1.0;
        for (int k = 1; k < m; k++) {
            phiPower *= phi;
            inflation += 2.0 * (1.0 - (double) k / m) * phiPower;
        }
        double noise = sigma * Math.sqrt(inflation / m);
        return Math.abs(DescriptiveStatistics.mean(spread)) / noise;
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
