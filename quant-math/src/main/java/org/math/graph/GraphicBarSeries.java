package org.math.graph;

import java.util.Arrays;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Serie de barres definie par des intervalles en abscisse et des hauteurs en ordonnee.
 */
@Getter
public class GraphicBarSeries extends GraphicSeries {

    private static final Logger log = LoggerFactory.getLogger(GraphicBarSeries.class);
    private static final String LOG_TAG = "[GRAPHIC BAR SERIES]";

    private final double[] xStart;
    private final double[] xEnd;
    private final double[] yValues;

    /**
     * Construit une serie de barres a partir des bornes et des hauteurs.
     */
    public GraphicBarSeries(String name, double[] xStart, double[] xEnd, double[] yValues, GraphicSeriesStyle style) {
        super(name, midpoints(xStart, xEnd), toVector(yValues), style);
        validate(xStart, xEnd, yValues);
        this.xStart = Arrays.copyOf(xStart, xStart.length);
        this.xEnd = Arrays.copyOf(xEnd, xEnd.length);
        this.yValues = Arrays.copyOf(yValues, yValues.length);

        log.debug("{} constructorCompleted name={} size={}", LOG_TAG, name, this.yValues.length);
    }

    private static void validate(double[] xStart, double[] xEnd, double[] yValues) {
        if (xStart == null || xEnd == null || yValues == null) {
            log.error("{} invalidArgument reason=nullArray", LOG_TAG);
            throw new IllegalArgumentException("Arrays cannot be null");
        }
        if (xStart.length != yValues.length || xEnd.length != yValues.length || yValues.length == 0) {
            log.error("{} invalidArgument reason=sizeMismatchOrEmpty xStartSize={} xEndSize={} ySize={}",
                    LOG_TAG, xStart.length, xEnd.length, yValues.length);
            throw new IllegalArgumentException("Arrays must be non-empty and of equal length");
        }
    }

    // midpoints(...) et toVector(...) à adapter à ton Vector existant
    private static org.math.vector.Vector midpoints(double[] xStart, double[] xEnd) {
        validate(xStart, xEnd, new double[xStart == null ? 0 : xStart.length]);
        double[] centers = new double[xStart.length];
        for (int i = 0; i < xStart.length; i++) {
            centers[i] = 0.5 * (xStart[i] + xEnd[i]);
        }
        return new org.math.vector.ArrayVector(centers);
    }

    private static org.math.vector.Vector toVector(double[] values) {
        if (values == null) {
            log.error("{} invalidArgument reason=nullValues", LOG_TAG);
            throw new IllegalArgumentException("Values cannot be null");
        }
        return new org.math.vector.ArrayVector(Arrays.copyOf(values, values.length));
    }
}