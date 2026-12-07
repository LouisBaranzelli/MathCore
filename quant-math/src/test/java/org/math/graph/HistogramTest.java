package org.math.graph;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.math.graph.Graphic;
import org.math.graph.GraphicBarSeries;
import org.math.graph.GraphicSeriesStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.tools.Histogram;

/**
 * Tests d'affichage et d'export d'un histogramme via Graphic.
 */
class HistogramDisplayTest {

    private static final Logger logger = LoggerFactory.getLogger(HistogramDisplayTest.class);


    public static void main(String[] args) throws IOException {
        System.out.println("==========================================");
        System.out.println("      TEST COMPLET DU MODULE HISTOGRAM    ");
        System.out.println("==========================================\n");
        logger.trace("Entering shouldBuildHistogramSeriesAndExportImage");

        double[] sample = {
                -1.4, -0.8, -0.5, -0.3, -0.2, -0.1, 0.0, 0.1, 0.2, 0.3,
                0.4, 0.5, 0.7, 0.9, 1.2, -0.6, 0.15, 0.25, -0.15, 0.6
        };
        int binCount = 10;

        Histogram histogram = new Histogram(sample, binCount);
        double[] edges = histogram.getEdges();
        double[] densities = histogram.getDensities();

        double[] xStart = Arrays.copyOfRange(edges, 0, binCount);
        double[] xEnd = Arrays.copyOfRange(edges, 1, binCount + 1);

        GraphicSeriesStyle style = new GraphicSeriesStyle();
        style.setColor(new Color(70, 130, 180));

        GraphicBarSeries barSeries = new GraphicBarSeries("Sample density", xStart, xEnd, densities, style);

        Graphic graphic = new Graphic("Empirical Histogram", "Value", "Density");
        graphic.addSeries(barSeries);

        Path tempPng = Files.createTempFile("histogram-test-", ".png");
        try {
            graphic.save(tempPng.toFile(), 800, 600);
            assertTrue(Files.exists(tempPng) && Files.size(tempPng) > 0L);

            if (!GraphicsEnvironment.isHeadless()) {
                graphic.show(800, 600);
            }
        } finally {
            Files.deleteIfExists(tempPng);
        }

        logger.debug("Exiting shouldBuildHistogramSeriesAndExportImage");
    }
}