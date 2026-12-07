package org.math.graph;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.Setter;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Conteneur principal d'un graphique avec affichage Swing et export image.
 */
@Getter
@Setter
public class Graphic {

    private static final Logger logger = LoggerFactory.getLogger(Graphic.class);

    private String title;
    private String xAxisLabel;
    private String yAxisLabel;
    private boolean showGrid;
    private boolean showLegend;

    private final List<GraphicSeries> seriesList;

    /**
     * Cree un graphique avec des libelles par defaut.
     */
    public Graphic() {
        this("Graphique", "X", "Y");
        logger.trace("Entering default Graphic constructor");
        logger.debug("Exiting default Graphic constructor");
    }

    /**
     * Cree un graphique avec titre et libelles d'axes.
     */
    public Graphic(String title, String xAxisLabel, String yAxisLabel) {
        logger.trace("Entering Graphic constructor with title={}, xAxisLabel={}, yAxisLabel={}",
                title, xAxisLabel, yAxisLabel);
        this.title = title;
        this.xAxisLabel = xAxisLabel;
        this.yAxisLabel = yAxisLabel;
        this.showGrid = true;
        this.showLegend = true;
        this.seriesList = new ArrayList<>();
        logger.debug("Exiting Graphic constructor");
    }

    /**
     * Ajoute une serie existante au graphique.
     */
    public Graphic addSeries(GraphicSeries series) {
        logger.trace("Entering addSeries with series={}", series == null ? null : series.getName());
        if (series == null) {
            throw new IllegalArgumentException("Series cannot be null");
        }
        this.seriesList.add(series);
        logger.debug("Exiting addSeries with seriesCount={}", this.seriesList.size());
        return this;
    }

    /**
     * Cree et ajoute une serie lineaire a partir de vecteurs X et Y.
     */
    public GraphicSeries addSeries(String name, Vector x, Vector y) {
        logger.trace("Entering addSeries with name={}, xSize={}, ySize={}",
                name, x == null ? null : x.size(), y == null ? null : y.size());
        GraphicSeries series = new GraphicSeries(name, x, y);
        addSeries(series);
        logger.debug("Exiting addSeries for series={}", name);
        return series;
    }

    /**
     * Retire une serie du graphique.
     */
    public boolean removeSeries(GraphicSeries series) {
        logger.trace("Entering removeSeries with series={}", series == null ? null : series.getName());
        boolean removed = this.seriesList.remove(series);
        logger.debug("Exiting removeSeries with removed={}", removed);
        return removed;
    }

    /**
     * Supprime toutes les series du graphique.
     */
    public void clearAllSeries() {
        logger.trace("Entering clearAllSeries");
        this.seriesList.clear();
        logger.debug("Exiting clearAllSeries");
    }

    /**
     * Retourne une vue non modifiable des series.
     */
    public List<GraphicSeries> getSeriesList() {
        logger.trace("Entering getSeriesList");
        List<GraphicSeries> view = Collections.unmodifiableList(seriesList);
        logger.debug("Exiting getSeriesList with size={}", view.size());
        return view;
    }

    /**
     * Calcule la borne inferieure globale sur l'axe X.
     */
    public double getXMin() {
        logger.trace("Entering getXMin");
        double min = Double.POSITIVE_INFINITY;
        for (GraphicSeries s : seriesList) {
            if (s instanceof GraphicBarSeries barSeries) {
                for (double v : barSeries.getXStart()) {
                    if (v < min) {
                        min = v;
                    }
                }
            } else {
                double v = minOfVector(s.getXData());
                if (v < min) {
                    min = v;
                }
            }
        }
        double result = Double.isFinite(min) ? min : 0.0;
        logger.debug("Exiting getXMin with xMin={}", result);
        return result;
    }

    /**
     * Calcule la borne superieure globale sur l'axe X.
     */
    public double getXMax() {
        logger.trace("Entering getXMax");
        double max = Double.NEGATIVE_INFINITY;
        for (GraphicSeries s : seriesList) {
            if (s instanceof GraphicBarSeries barSeries) {
                for (double v : barSeries.getXEnd()) {
                    if (v > max) {
                        max = v;
                    }
                }
            } else {
                double v = maxOfVector(s.getXData());
                if (v > max) {
                    max = v;
                }
            }
        }
        double result = Double.isFinite(max) ? max : 1.0;
        logger.debug("Exiting getXMax with xMax={}", result);
        return result;
    }

    /**
     * Calcule la borne inferieure globale sur l'axe Y.
     */
    public double getYMin() {
        logger.trace("Entering getYMin");
        double result = seriesList.stream().mapToDouble(s -> minOfVector(s.getYData())).min().orElse(0.0);
        logger.debug("Exiting getYMin with yMin={}", result);
        return result;
    }

    /**
     * Calcule la borne superieure globale sur l'axe Y.
     */
    public double getYMax() {
        logger.trace("Entering getYMax");
        double result = seriesList.stream().mapToDouble(s -> maxOfVector(s.getYData())).max().orElse(1.0);
        logger.debug("Exiting getYMax with yMax={}", result);
        return result;
    }

    private static double minOfVector(Vector vec) {
        logger.trace("Entering minOfVector with size={}", vec == null ? null : vec.size());
        if (vec == null || vec.size() == 0) {
            logger.debug("Exiting minOfVector with default 0.0");
            return 0.0;
        }
        double min = vec.getValue(0);
        for (int i = 1; i < vec.size(); i++) {
            if (vec.getValue(i) < min) {
                min = vec.getValue(i);
            }
        }
        logger.debug("Exiting minOfVector with min={}", min);
        return min;
    }

    private static double maxOfVector(Vector vec) {
        logger.trace("Entering maxOfVector with size={}", vec == null ? null : vec.size());
        if (vec == null || vec.size() == 0) {
            logger.debug("Exiting maxOfVector with default 0.0");
            return 0.0;
        }
        double max = vec.getValue(0);
        for (int i = 1; i < vec.size(); i++) {
            if (vec.getValue(i) > max) {
                max = vec.getValue(i);
            }
        }
        logger.debug("Exiting maxOfVector with max={}", max);
        return max;
    }

    /**
     * Affiche le graphique dans une fenetre de taille par defaut.
     */
    public void show() {
        logger.trace("Entering show");
        show(800, 600);
        logger.debug("Exiting show");
    }

    /**
     * Affiche le graphique dans une fenetre aux dimensions donnees.
     */
    public void show(int width, int height) {
        logger.trace("Entering show with width={}, height={}", width, height);
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(this.getTitle());
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.setSize(width, height);
            frame.setLocationRelativeTo(null);
            frame.add(new GraphicPanel(this));
            frame.setVisible(true);
        });
        logger.debug("Exiting show with width={}, height={}", width, height);
    }

    /**
     * Exporte le graphique vers un fichier image.
     */
    public void save(File file, int width, int height) throws IOException {
        logger.trace("Entering save with file={}, width={}, height={}",
                file == null ? null : file.getPath(), width, height);
        if (file == null) {
            throw new IllegalArgumentException("File cannot be null");
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        GraphicPanel panel = new GraphicPanel(this);
        panel.setSize(width, height);

        Graphics2D g2 = image.createGraphics();
        panel.paintAll(g2);
        g2.dispose();

        String fileName = file.getName();
        String format = "png";
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0 && dotIndex < fileName.length() - 1) {
            format = fileName.substring(dotIndex + 1);
        }

        boolean written = ImageIO.write(image, format, file);
        if (!written) {
            throw new IOException("Unsupported image format: " + format);
        }
        logger.debug("Exiting save with format={}", format);
    }

    /**
     * Exporte le graphique vers un chemin fichier en 800x600.
     */
    public void save(String filePath) throws IOException {
        logger.trace("Entering save with filePath={}", filePath);
        if (filePath == null) {
            throw new IllegalArgumentException("File path cannot be null");
        }
        save(new File(filePath), 800, 600);
        logger.debug("Exiting save with filePath={}", filePath);
    }

    private static class GraphicPanel extends JPanel {
        private final Graphic graphic;

        GraphicPanel(Graphic graphic) {
            this.graphic = graphic;
            setBackground(Color.WHITE);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int padding = 70;
            int width = getWidth() - 2 * padding;
            int height = getHeight() - 2 * padding;

            if (width <= 0 || height <= 0) {
                return;
            }

            double xMin = graphic.getXMin();
            double xMax = graphic.getXMax();
            double yMin = graphic.getYMin();
            double yMax = graphic.getYMax();

            if (xMin == xMax) {
                xMin -= 1.0;
                xMax += 1.0;
            }
            if (yMin == yMax) {
                yMin -= 1.0;
                yMax += 1.0;
            }

            // 1. Titre principal
            g2.setColor(Color.BLACK);
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            FontMetrics fmTitle = g2.getFontMetrics();
            int titleWidth = fmTitle.stringWidth(graphic.getTitle());
            g2.drawString(graphic.getTitle(), (getWidth() - titleWidth) / 2, padding / 2);

            // 2. Quadrillage et graduations
            int numTicks = 10;
            g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
            FontMetrics fmTicks = g2.getFontMetrics();

            for (int i = 0; i <= numTicks; i++) {
                int x = padding + (i * width / numTicks);
                double xVal = xMin + (i * (xMax - xMin) / numTicks);
                String xLabel = String.format("%.2f", xVal);

                if (graphic.isShowGrid()) {
                    g2.setColor(new Color(230, 230, 230));
                    g2.drawLine(x, padding, x, padding + height);
                }

                g2.setColor(Color.BLACK);
                g2.drawLine(x, padding + height, x, padding + height + 5);
                int labelWidth = fmTicks.stringWidth(xLabel);
                g2.drawString(xLabel, x - labelWidth / 2, padding + height + 18);

                int y = padding + height - (i * height / numTicks);
                double yVal = yMin + (i * (yMax - yMin) / numTicks);
                String yLabel = String.format("%.2f", yVal);

                if (graphic.isShowGrid()) {
                    g2.setColor(new Color(230, 230, 230));
                    g2.drawLine(padding, y, padding + width, y);
                }

                g2.setColor(Color.BLACK);
                g2.drawLine(padding - 5, y, padding, y);
                g2.drawString(yLabel, padding - 10 - fmTicks.stringWidth(yLabel), y + 4);
            }

            // 3. Axes
            g2.setColor(Color.DARK_GRAY);
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawLine(padding, padding + height, padding + width, padding + height);
            g2.drawLine(padding, padding, padding, padding + height);

            // 4. Libelles des axes
            g2.setFont(new Font("SansSerif", Font.BOLD, 12));
            FontMetrics fmLabel = g2.getFontMetrics();

            if (graphic.getXAxisLabel() != null) {
                int xLabelWidth = fmLabel.stringWidth(graphic.getXAxisLabel());
                g2.drawString(graphic.getXAxisLabel(), padding + (width - xLabelWidth) / 2, getHeight() - 15);
            }

            if (graphic.getYAxisLabel() != null) {
                AffineTransform oldTransform = g2.getTransform();
                g2.rotate(-Math.PI / 2);
                int yLabelWidth = fmLabel.stringWidth(graphic.getYAxisLabel());
                g2.drawString(graphic.getYAxisLabel(), -(padding + (height + yLabelWidth) / 2), 20);
                g2.setTransform(oldTransform);
            }

            // 5. Dessin des series
            for (GraphicSeries series : graphic.getSeriesList()) {
                GraphicSeriesStyle style = series.getStyle();

                if (series instanceof GraphicBarSeries barSeries) {
                    double[] xStart = barSeries.getXStart();
                    double[] xEnd = barSeries.getXEnd();
                    double[] yValues = barSeries.getYValues();

                    double baseVal = Math.max(yMin, Math.min(0.0, yMax));
                    int yBase = (int) (padding + height - (baseVal - yMin) / (yMax - yMin) * height);

                    g2.setColor(style.getColor());
                    for (int i = 0; i < yValues.length; i++) {
                        int xLeft = (int) (padding + (xStart[i] - xMin) / (xMax - xMin) * width);
                        int xRight = (int) (padding + (xEnd[i] - xMin) / (xMax - xMin) * width);
                        int yTop = (int) (padding + height - (yValues[i] - yMin) / (yMax - yMin) * height);

                        int barWidth = Math.max(1, xRight - xLeft);
                        int top = Math.min(yTop, yBase);
                        int barHeight = Math.max(1, Math.abs(yBase - yTop));

                        g2.fillRect(xLeft, top, barWidth, barHeight);
                    }
                    continue;
                }

                Vector xData = series.getXData();
                Vector yData = series.getYData();

                if (style.getLineStyle() != GraphicSeriesStyle.LineStyle.NONE) {
                    Stroke stroke;
                    if (style.getLineStyle() == GraphicSeriesStyle.LineStyle.DASHED) {
                        stroke = new BasicStroke(
                                style.getStrokeWidth(),
                                BasicStroke.CAP_BUTT,
                                BasicStroke.JOIN_MITER,
                                10.0f,
                                new float[] {8.0f, 4.0f},
                                0.0f);
                    } else {
                        stroke = new BasicStroke(style.getStrokeWidth());
                    }

                    g2.setColor(style.getColor());
                    g2.setStroke(stroke);

                    for (int i = 0; i < series.getItemCount() - 1; i++) {
                        int x1 = (int) (padding + (xData.getValue(i) - xMin) / (xMax - xMin) * width);
                        int y1 = (int) (padding + height - (yData.getValue(i) - yMin) / (yMax - yMin) * height);
                        int x2 = (int) (padding + (xData.getValue(i + 1) - xMin) / (xMax - xMin) * width);
                        int y2 = (int) (padding + height - (yData.getValue(i + 1) - yMin) / (yMax - yMin) * height);

                        g2.drawLine(x1, y1, x2, y2);
                    }
                }

                if (style.getMarkerStyle() != GraphicSeriesStyle.MarkerStyle.NONE) {
                    g2.setColor(style.getColor());

                    float size = (series instanceof GraphicScatterSeries scatterSeries)
                            ? scatterSeries.getMarkerSize()
                            : 6.0f;
                    int halfSize = (int) (size / 2.0f);

                    for (int i = 0; i < series.getItemCount(); i++) {
                        int x = (int) (padding + (xData.getValue(i) - xMin) / (xMax - xMin) * width);
                        int y = (int) (padding + height - (yData.getValue(i) - yMin) / (yMax - yMin) * height);

                        switch (style.getMarkerStyle()) {
                            case CIRCLE -> g2.fillOval(x - halfSize, y - halfSize, (int) size, (int) size);
                            case SQUARE -> g2.fillRect(x - halfSize, y - halfSize, (int) size, (int) size);
                            case CROSS -> {
                                g2.setStroke(new BasicStroke(1.5f));
                                g2.drawLine(x - halfSize, y, x + halfSize, y);
                                g2.drawLine(x, y - halfSize, x, y + halfSize);
                            }
                            default -> { }
                        }
                    }
                }
            }

            // 6. Legende
            if (graphic.isShowLegend()) {
                int legendX = padding + 20;
                int legendY = padding + 20;
                g2.setFont(new Font("SansSerif", Font.PLAIN, 12));

                for (GraphicSeries series : graphic.getSeriesList()) {
                    g2.setColor(series.getStyle().getColor());
                    g2.fillRect(legendX, legendY, 15, 10);
                    g2.setColor(Color.BLACK);
                    g2.drawString(series.getName(), legendX + 22, legendY + 10);
                    legendY += 20;
                }
            }
        }
    }
}