package org.fin.definitions.spread;

import org.fin.definitions.candles.CandleTimeSerie;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.ImmutableDoubleTimeSerie;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Spread couvert entre deux jambes, en prix bruts : s = y − alpha − beta·x.
 * Avec alpha et beta issus d'une régression OLS de y sur x, s est centré sur 0 à l'équilibre
 * et sa variation est le P&L d'une position long 1 y / short beta x.
 */
public final class HedgeSpread {

    private static final Logger log = LoggerFactory.getLogger(HedgeSpread.class);
    private static final String LOG_TAG = "[HEDGE SPREAD]";

    private HedgeSpread() {
    }

    /** Spread résiduel pour deux prix observés au même instant. */
    public static double value(double y, double x, double alpha, double beta) {
        return y - alpha - beta * x;
    }

    /** Écart à l'équilibre en nombre d'écarts-types du spread. */
    public static double zScore(double y, double x, double alpha, double beta, double sigma) {
        if (!(sigma > 0) || Double.isInfinite(sigma)) {
            log.error("{} invalidArgument reason=nonPositiveSigma sigma={}", LOG_TAG, sigma);
            throw new IllegalArgumentException("sigma must be strictly positive and finite");
        }
        return value(y, x, alpha, beta) / sigma;
    }

    /**
     * Spread point par point de deux vecteurs de prix alignés (même taille, même instant à chaque indice).
     * Variante sans horodatage de {@link #series}, pour les calculs statistiques sur des fenêtres.
     */
    public static Vector values(Vector y, Vector x, double alpha, double beta) {
        log.trace("{} valuesStart alpha={} beta={}", LOG_TAG, alpha, beta);
        if (y == null || x == null) {
            log.error("{} invalidArgument reason=nullVector", LOG_TAG);
            throw new NullPointerException("vectors must not be null");
        }
        if (!Double.isFinite(alpha) || !Double.isFinite(beta)) {
            log.error("{} invalidArgument reason=nonFiniteCoefficient alpha={} beta={}", LOG_TAG, alpha, beta);
            throw new IllegalArgumentException("alpha and beta must be finite");
        }
        if (y.size() != x.size()) {
            log.error("{} invalidArgument reason=sizeMismatch ySize={} xSize={}", LOG_TAG, y.size(), x.size());
            throw new IllegalArgumentException("vectors have different sizes");
        }
        double[] values = new double[y.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = value(y.getValue(i), x.getValue(i), alpha, beta);
        }
        log.debug("{} valuesCompleted size={}", LOG_TAG, values.length);
        return new ArrayVector(values);
    }

    /**
     * Série du spread sur les prix de clôture, calculée instant par instant avec {@link #value}.
     * Les deux séries doivent partager taille, timeframe et timestamps.
     */
    public static DoubleTimeSerie series(CandleTimeSerie y, CandleTimeSerie x, double alpha, double beta)
            throws InvalidTimeSerieException {
        log.trace("{} seriesStart alpha={} beta={}", LOG_TAG, alpha, beta);
        if (y == null || x == null) {
            log.error("{} invalidArgument reason=nullSerie", LOG_TAG);
            throw new NullPointerException("series must not be null");
        }
        if (!Double.isFinite(alpha) || !Double.isFinite(beta)) {
            log.error("{} invalidArgument reason=nonFiniteCoefficient alpha={} beta={}", LOG_TAG, alpha, beta);
            throw new IllegalArgumentException("alpha and beta must be finite");
        }
        if (y.size() != x.size()) {
            log.error("{} invalidArgument reason=sizeMismatch ySize={} xSize={}", LOG_TAG, y.size(), x.size());
            throw new IllegalArgumentException("series have different sizes");
        }
        if (y.getTimeFrame() != x.getTimeFrame()) {
            log.error("{} invalidArgument reason=timeFrameMismatch", LOG_TAG);
            throw new IllegalArgumentException("series have different timeframes");
        }

        int size = y.size();
        long[] timestamps = new long[size];
        double[] values = new double[size];
        for (int i = 0; i < size; i++) {
            if (y.getTimestamp(i) != x.getTimestamp(i)) {
                log.error("{} invalidArgument reason=unsynchronizedTimestamps index={}", LOG_TAG, i);
                throw new IllegalArgumentException("series timestamps are not synchronized");
            }
            timestamps[i] = y.getTimestamp(i);
            values[i] = value(y.getValue(i), x.getValue(i), alpha, beta);
        }

        DoubleTimeSerie spread = new ImmutableDoubleTimeSerie(new IrregularTimeGrid(timestamps), values);
        log.debug("{} seriesCompleted size={}", LOG_TAG, size);
        return spread;
    }
}
