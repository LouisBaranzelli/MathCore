package org.statistics.tools;

import java.util.Arrays;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Histogramme empirique construit a partir d'un echantillon de valeurs.
 */
@Getter
public class Histogram {

    private static final Logger log = LoggerFactory.getLogger(Histogram.class);
    private static final String LOG_TAG = "[HISTOGRAM]";

    private final double[] edges;
    private final double[] counts;
    private final double[] densities;

    /**
     * Construit un histogramme a classes de largeur constante.
     */
    public Histogram(double[] values, int binCount) {
        log.trace("{} constructorStart size={} binCount={}", LOG_TAG, values == null ? null : values.length, binCount);

        if (values == null || values.length == 0) {
            log.error("{} invalidArgument reason=nullOrEmptyValues", LOG_TAG);
            throw new IllegalArgumentException("Values cannot be null or empty");
        }
        if (binCount < 1) {
            log.error("{} invalidArgument reason=binCountTooSmall binCount={}", LOG_TAG, binCount);
            throw new IllegalArgumentException("Bin count must be at least 1");
        }

        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (double v : values) {
            if (!Double.isFinite(v)) {
                log.error("{} invalidArgument reason=nonFiniteValue value={}", LOG_TAG, v);
                throw new IllegalArgumentException("Values must be finite");
            }
            if (v < min) {
                min = v;
            }
            if (v > max) {
                max = v;
            }
        }

        if (min == max) {
            log.warn("{} degenerateRange reason=identicalValues value={} action=expandRange", LOG_TAG, min);
            min -= 0.5;
            max += 0.5;
        }

        double width = (max - min) / binCount;
        this.edges = new double[binCount + 1];
        for (int i = 0; i <= binCount; i++) {
            this.edges[i] = min + i * width;
        }
        this.edges[binCount] = max;

        this.counts = new double[binCount];
        for (double v : values) {
            int idx = (int) ((v - min) / width);
            if (idx >= binCount) {
                idx = binCount - 1;
            }
            this.counts[idx]++;
        }

        this.densities = new double[binCount];
        double total = values.length;
        for (int i = 0; i < binCount; i++) {
            this.densities[i] = this.counts[i] / (total * width);
        }

        log.debug("{} constructorCompleted binCount={} min={} max={}", LOG_TAG, binCount, min, max);
    }

    /**
     * Retourne une copie defensive des bornes de classes.
     */
    public double[] getEdges() {
        return Arrays.copyOf(this.edges, this.edges.length);
    }

    /**
     * Retourne une copie defensive des effectifs par classe.
     */
    public double[] getCounts() {
        return Arrays.copyOf(this.counts, this.counts.length);
    }

    /**
     * Retourne une copie defensive des densites par classe.
     */
    public double[] getDensities() {
        return Arrays.copyOf(this.densities, this.densities.length);
    }
}