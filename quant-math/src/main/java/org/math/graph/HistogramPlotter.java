package org.math.graph;

import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.tools.Histogram;

/**
 * Utilitaire de conversion entre objets statistiques et series graphiques.
 */
public final class HistogramPlotter {

    private static final Logger log = LoggerFactory.getLogger(HistogramPlotter.class);
    private static final String LOG_TAG = "[HISTOGRAM PLOTTER]";

    private HistogramPlotter() {
    }

    /**
     * Affiche un histogramme dans une fenetre graphique.
     */
    public static void showHistogram(Histogram histogram, String title, GraphicSeriesStyle style) {
        log.trace("{} showHistogramStart title={}", LOG_TAG, title);

        if (histogram == null) {
            log.error("{} invalidArgument reason=nullHistogram", LOG_TAG);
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

        log.debug("{} showHistogramCompleted title={} binCount={}", LOG_TAG, title, binCount);
    }
}