package org.fin.strategies.pairs;

import org.fin.instruments.Instrument;
import org.fin.spread.HedgeSpread;
import org.fin.strategies.Calibration;
import org.fin.strategies.Leg;
import org.fin.strategies.Side;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

/**
 * Relation de cointégration entre deux jambes, en prix bruts, figée au screen.
 * Spread : s = P(dependent) − alpha − beta·P(hedge), voir {@link HedgeSpread}.
 *
 * @param dependent   jambe y, celle qu'on achète sur un signal LONG
 * @param hedge       jambe x, couverte à raison de beta actions par action y
 * @param timeFrame   unité de temps des bougies d'estimation (demi-vie et sigma s'y rapportent)
 * @param alpha       ordonnée à l'origine OLS
 * @param beta        ratio de couverture OLS, en nombre d'actions
 * @param sigma       écart-type du spread sur la fenêtre d'estimation
 * @param halfLife    demi-vie du retour à la moyenne, en nombre de bougies
 * @param at          fin de la fenêtre d'estimation, epoch secondes
 * @param reliability score de 0 à 1, pas une probabilité
 */
public record PairTradingCalibration(Instrument dependent,
                                     Instrument hedge,
                                     TimeFrame timeFrame,
                                     double alpha,
                                     double beta,
                                     double sigma,
                                     double halfLife,
                                     long at,
                                     double reliability
                                    ) implements Calibration {

    private static final Logger log = LoggerFactory.getLogger(PairTradingCalibration.class);
    private static final String LOG_TAG = "[PAIR TRADING CALIBRATION]";

    public PairTradingCalibration {
        if (dependent == null || hedge == null) {
            log.error("{} invalidArgument reason=nullInstrument", LOG_TAG);
            throw new NullPointerException("instruments must not be null");
        }
        if (dependent.equals(hedge)) {
            log.error("{} invalidArgument reason=identicalLegs ticker={}", LOG_TAG, dependent.getTicker());
            throw new IllegalArgumentException("dependent and hedge must differ");
        }
        if (timeFrame == null) {
            log.error("{} invalidArgument reason=nullTimeFrame", LOG_TAG);
            throw new NullPointerException("timeFrame must not be null");
        }
        if (!Double.isFinite(alpha) || !Double.isFinite(beta)) {
            log.error("{} invalidArgument reason=nonFiniteCoefficient alpha={} beta={}", LOG_TAG, alpha, beta);
            throw new IllegalArgumentException("alpha and beta must be finite");
        }
        if (!(sigma > 0) || Double.isInfinite(sigma)) {
            log.error("{} invalidArgument reason=nonPositiveSigma sigma={}", LOG_TAG, sigma);
            throw new IllegalArgumentException("sigma must be strictly positive and finite");
        }
        if (!(halfLife > 0) || Double.isInfinite(halfLife)) {
            log.error("{} invalidArgument reason=noMeanReversion halfLife={}", LOG_TAG, halfLife);
            throw new IllegalArgumentException("halfLife must be strictly positive and finite");
        }
        if (!(reliability >= 0 && reliability <= 1)) {
            log.error("{} invalidArgument reason=reliabilityOutOfRange reliability={}", LOG_TAG, reliability);
            throw new IllegalArgumentException("reliability must be in [0, 1]");
        }
    }

    /** Identité de la paire : ses deux instruments, sans sens, α, β, date ni unité de temps (voir {@link PairKey}). */
    @Override
    public PairKey key() {
        return new PairKey(dependent, hedge);
    }

    /**
     * Jambes du spread s = y − α − β·x. LONG spread : +1 dependent et −β hedge (hedge SHORT si β &gt; 0, LONG si β &lt; 0,
     * poids |β|) ; SHORT spread : l'inverse. Sans jambe hedge si β = 0.
     */
    @Override
    public List<Leg> legs(Side direction) {
        Objects.requireNonNull(direction, "direction must not be null");
        Side opposite = direction == Side.LONG ? Side.SHORT : Side.LONG;
        Leg dependentLeg = new Leg(dependent, direction, 1.0);
        if (beta == 0.0) {
            return List.of(dependentLeg);
        }
        return List.of(dependentLeg, new Leg(hedge, beta > 0 ? opposite : direction, Math.abs(beta)));
    }

    /** Spread pour deux prix observés au même instant. */
    public double spread(double dependentPrice, double hedgePrice) {
        return HedgeSpread.value(dependentPrice, hedgePrice, alpha, beta);
    }

    /** Écart à l'équilibre en nombre d'écarts-types. */
    public double zScore(double dependentPrice, double hedgePrice) {
        return HedgeSpread.zScore(dependentPrice, hedgePrice, alpha, beta, sigma);
    }
}
