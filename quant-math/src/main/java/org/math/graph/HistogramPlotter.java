package org.math.graph;

import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.tools.Histogram;

/**
 * Utilitaire de conversion entre objets statistiques et series graphiques.
 */
public final class HistogramPlotter {

    private static final Logger logger = LoggerFactory.getLogger(HistogramPlotter.class);

    private HistogramPlotter() {
    }

    /**
     * Affiche un histogramme dans une fenetre graphique.
     */
    public static void showHistogram(Histogram histogram, String title, GraphicSeriesStyle style) {
        logger.trace("Entering showHistogram with title={}", title);

        if (histogram == null) {
            throw new IllegalArgumentException("Histogram cannot be null");
        }

        double[] edges = histogram.getEdges();
        double[] densities = histogram.getDensities();
        int binCount = densities.length;

        double[] xStart = Arrays.copyOfRange(edges, 0, binCount);
        double[] xEnd = Arrays.copyOfRange(edges, 1, binCount + 1);

        GraphicBarSeries series = new GraphicBarSeries(title, xStart, xEnd, densities, style);
        Graphic graphic = new Graphic(title, "X", "Density");
        graphic.addSeries(series);
        graphic.show();

        logger.debug("Exiting showHistogram with binCount={}", binCount);
    }
}