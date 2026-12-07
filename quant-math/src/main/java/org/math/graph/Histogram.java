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

    private static final Logger logger = LoggerFactory.getLogger(Histogram.class);

    private final double[] edges;
    private final double[] counts;
    private final double[] densities;

    /**
     * Construit un histogramme a classes de largeur constante.
     */
    public Histogram(double[] values, int binCount) {
        logger.trace("Entering Histogram constructor with valuesLength={}, binCount={}",
                values == null ? null : values.length, binCount);

        if (values == null || values.length == 0) {
            throw new IllegalArgumentException("Values cannot be null or empty");
        }
        if (binCount < 1) {
            throw new IllegalArgumentException("Bin count must be at least 1");
        }

        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (double v : values) {
            if (!Double.isFinite(v)) {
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
            logger.warn("All sample values are identical ({}), expanding range slightly", min);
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

        logger.debug("Exiting Histogram constructor with binCount={}, min={}, max={}", binCount, min, max);
    }

    /**
     * Retourne une copie defensive des bornes de classes.
     */
    public double[] getEdges() {
        logger.trace("Entering getEdges");
        double[] copy = Arrays.copyOf(this.edges, this.edges.length);
        logger.debug("Exiting getEdges with length={}", copy.length);
        return copy;
    }

    /**
     * Retourne une copie defensive des effectifs par classe.
     */
    public double[] getCounts() {
        logger.trace("Entering getCounts");
        double[] copy = Arrays.copyOf(this.counts, this.counts.length);
        logger.debug("Exiting getCounts with length={}", copy.length);
        return copy;
    }

    /**
     * Retourne une copie defensive des densites par classe.
     */
    public double[] getDensities() {
        logger.trace("Entering getDensities");
        double[] copy = Arrays.copyOf(this.densities, this.densities.length);
        logger.debug("Exiting getDensities with length={}", copy.length);
        return copy;
    }
}