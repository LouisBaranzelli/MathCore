package org.statistics.timeseries;

import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.random.RandomGenerator;

/**
 * Simulation de processus de référence à bruit gaussien, pour tester des méthodes de séries temporelles
 * (racine unitaire, cointégration) sur des données dont on connaît la vraie loi.
 * Le générateur est fourni par l'appelant : une graine fixe rend la simulation reproductible.
 * <ul>
 *   <li>Marche aléatoire, I(1) : x(t) = x(t−1) + σ·ε(t).</li>
 *   <li>AR(1) stationnaire, I(0) : u(t) = φ·u(t−1) + σ·ε(t), |φ| &lt; 1, demi-vie −ln 2 / ln φ pour 0 &lt; φ &lt; 1.</li>
 *   <li>Paire cointégrée : y(t) = α + β·x(t) + u(t), avec u un AR(1).</li>
 * </ul>
 */
public final class SimulatedSeries {

    private static final Logger log = LoggerFactory.getLogger(SimulatedSeries.class);
    private static final String LOG_TAG = "[SIMULATED SERIES]";

    private SimulatedSeries() {
    }

    /** Marche aléatoire de {@code n} points partant de {@code start} : x(0) = start. */
    public static Vector randomWalk(int n, double start, double sigma, RandomGenerator random) {
        log.trace("{} randomWalkStart n={} start={} sigma={}", LOG_TAG, n, start, sigma);
        checkCommon(n, sigma, random);
        if (!Double.isFinite(start)) {
            log.error("{} invalidArgument reason=nonFiniteStart start={}", LOG_TAG, start);
            throw new IllegalArgumentException("start must be finite");
        }
        double[] values = new double[n];
        values[0] = start;
        for (int t = 1; t < n; t++) {
            values[t] = values[t - 1] + sigma * random.nextGaussian();
        }
        log.debug("{} randomWalkCompleted n={}", LOG_TAG, n);
        return new ArrayVector(values);
    }

    /**
     * AR(1) centré de {@code n} points. u(0) est tiré dans la loi stationnaire N(0, σ² / (1 − φ²)) :
     * la série est stationnaire dès le premier point, sans période de chauffe.
     */
    public static Vector ar1(int n, double phi, double sigma, RandomGenerator random) {
        log.trace("{} ar1Start n={} phi={} sigma={}", LOG_TAG, n, phi, sigma);
        checkCommon(n, sigma, random);
        if (!(Math.abs(phi) < 1)) {
            log.error("{} invalidArgument reason=nonStationaryPhi phi={}", LOG_TAG, phi);
            throw new IllegalArgumentException("|phi| must be < 1");
        }
        double[] values = new double[n];
        values[0] = sigma / Math.sqrt(1 - phi * phi) * random.nextGaussian();
        for (int t = 1; t < n; t++) {
            values[t] = phi * values[t - 1] + sigma * random.nextGaussian();
        }
        log.debug("{} ar1Completed n={}", LOG_TAG, n);
        return new ArrayVector(values);
    }

    /**
     * Série cointégrée avec {@code x} : y(t) = α + β·x(t) + u(t), u un AR(1) de paramètres φ et σ,
     * indépendant de x. Le vrai vecteur de cointégration est (1, −β) et le vrai spread est u.
     */
    public static Vector cointegrated(Vector x, double alpha, double beta, double phi, double sigma, RandomGenerator random) {
        log.trace("{} cointegratedStart alpha={} beta={} phi={} sigma={}", LOG_TAG, alpha, beta, phi, sigma);
        if (x == null) {
            log.error("{} invalidArgument reason=nullX", LOG_TAG);
            throw new NullPointerException("x must not be null");
        }
        if (!Double.isFinite(alpha) || !Double.isFinite(beta)) {
            log.error("{} invalidArgument reason=nonFiniteCoefficient alpha={} beta={}", LOG_TAG, alpha, beta);
            throw new IllegalArgumentException("alpha and beta must be finite");
        }
        Vector noise = ar1(x.size(), phi, sigma, random);
        double[] values = new double[x.size()];
        for (int t = 0; t < values.length; t++) {
            values[t] = alpha + beta * x.getValue(t) + noise.getValue(t);
        }
        log.debug("{} cointegratedCompleted n={}", LOG_TAG, values.length);
        return new ArrayVector(values);
    }

    private static void checkCommon(int n, double sigma, RandomGenerator random) {
        if (random == null) {
            log.error("{} invalidArgument reason=nullRandom", LOG_TAG);
            throw new NullPointerException("random must not be null");
        }
        if (n < 1) {
            log.error("{} invalidArgument reason=nonPositiveSize n={}", LOG_TAG, n);
            throw new IllegalArgumentException("n must be >= 1");
        }
        if (!(sigma > 0) || Double.isInfinite(sigma)) {
            log.error("{} invalidArgument reason=nonPositiveSigma sigma={}", LOG_TAG, sigma);
            throw new IllegalArgumentException("sigma must be strictly positive and finite");
        }
    }
}
