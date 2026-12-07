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

    private static final Logger logger = LoggerFactory.getLogger(GraphicBarSeries.class);

    private final double[] xStart;
    private final double[] xEnd;
    private final double[] yValues;

    /**
     * Construit une serie de barres a partir des bornes et des hauteurs.
     */
    public GraphicBarSeries(String name, double[] xStart, double[] xEnd, double[] yValues, GraphicSeriesStyle style) {
        super(name, midpoints(xStart, xEnd), toVector(yValues), style);
        logger.trace("Entering GraphicBarSeries constructor with name={}, count={}",
                name, yValues == null ? null : yValues.length);

        validate(xStart, xEnd, yValues);
        this.xStart = Arrays.copyOf(xStart, xStart.length);
        this.xEnd = Arrays.copyOf(xEnd, xEnd.length);
        this.yValues = Arrays.copyOf(yValues, yValues.length);

        logger.debug("Exiting GraphicBarSeries constructor with count={}", this.yValues.length);
    }

    private static void validate(double[] xStart, double[] xEnd, double[] yValues) {
        logger.trace("Entering validate");
        if (xStart == null || xEnd == null || yValues == null) {
            throw new IllegalArgumentException("Arrays cannot be null");
        }
        if (xStart.length != yValues.length || xEnd.length != yValues.length || yValues.length == 0) {
            throw new IllegalArgumentException("Arrays must be non-empty and of equal length");
        }
        logger.debug("Exiting validate with length={}", yValues.length);
    }

    // midpoints(...) et toVector(...) à adapter à ton Vector existant
    private static org.math.vector.Vector midpoints(double[] xStart, double[] xEnd) {
        logger.trace("Entering midpoints");
        validate(xStart, xEnd, new double[xStart == null ? 0 : xStart.length]);
        double[] centers = new double[xStart.length];
        for (int i = 0; i < xStart.length; i++) {
            centers[i] = 0.5 * (xStart[i] + xEnd[i]);
        }
        org.math.vector.Vector result = new org.math.vector.ArrayVector(centers);
        logger.debug("Exiting midpoints with size={}", centers.length);
        return result;
    }

    private static org.math.vector.Vector toVector(double[] values) {
        logger.trace("Entering toVector");
        if (values == null) {
            throw new IllegalArgumentException("Values cannot be null");
        }
        org.math.vector.Vector result = new org.math.vector.ArrayVector(Arrays.copyOf(values, values.length));
        logger.debug("Exiting toVector with size={}", values.length);
        return result;
    }
}