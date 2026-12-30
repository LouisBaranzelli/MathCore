package org.fin.chart;

import org.fin.calendar.CandleTimestamps;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.CandleTimeGrid;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.LegendItem;
import org.jfree.chart.LegendItemCollection;
import org.jfree.chart.annotations.XYPointerAnnotation;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.ValueMarker;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.CandlestickRenderer;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.chart.title.LegendTitle;
import org.jfree.chart.ui.Layer;
import org.jfree.chart.ui.RectangleAnchor;
import org.jfree.chart.ui.RectangleEdge;
import org.jfree.chart.ui.RectangleInsets;
import org.jfree.chart.ui.TextAnchor;
import org.jfree.data.Range;
import org.jfree.data.xy.DefaultXYDataset;
import org.series.TimeTools;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.geom.Line2D;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.FieldPosition;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.DoubleSummaryStatistics;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;

/**
 * Graphique de bougies annotées, dessiné par JFreeChart. Chaque série a son panneau et son échelle de prix ; un panneau
 * peut aussi porter des courbes ({@link #addLines}). Tous partagent le même axe des dates (union des dates des séries).
 * <pre>{@code
 * new CandleChart("Paire TTE / BNP")
 *         .add(tte, List.of(CandleLabel.buy(entry), CandleLabel.sell(exit)))
 *         .add(bnp, List.of())
 *         .save(Path.of("charts/paire.png"));
 * }</pre>
 */
public final class CandleChart {

    static final Color UP_COLOR = new Color(0x0A8F6A);
    static final Color DOWN_COLOR = new Color(0xE34948);

    private static final Logger log = LoggerFactory.getLogger(CandleChart.class);
    private static final String LOG_TAG = "[CANDLE CHART]";

    private static final Color INK = new Color(0x191919);
    private static final Color SECONDARY_INK = new Color(0x666666);
    private static final Color GRID_COLOR = new Color(0xE7E7E7);
    // Laisse deviner la courbe qui passe sous un texte.
    private static final Color LABEL_BACKGROUND = new Color(255, 255, 255, 200);
    private static final Font LABEL_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 12);

    private static final Font LEGEND_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private static final Font LEVEL_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
    private static final BasicStroke LINE_STROKE = new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final BasicStroke LEVEL_STROKE = new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{6f, 4f}, 0f);

    private static final int DEFAULT_WIDTH = 1400;
    private static final int DEFAULT_PANEL_HEIGHT = 380;
    // Marge de prix laissée aux flèches et à leurs textes, en part de l'étendue des prix.
    private static final double PRICE_MARGIN = 0.25;
    private static final int ARROW_LENGTH = 26;
    private static final int LABEL_SPACING = 46;

    private final String title;
    private final List<Panel> panels = new ArrayList<>();

    /** Tracé d'un panneau : bougies de {@code serie}, ou courbe {@code line} sur leurs dates (null pour des bougies). */
    private record Track(CandleTimeSerie serie, CandleTimeGrid dates, List<CandleLabel> labels, ChartLine line) {

        /** Valeur que pointe une annotation : la courbe, ou l'extrême de la bougie du côté de la flèche. */
        private double anchor(int index, CandleLabel.Position position) {
            if (line != null) {
                return line.values().getValue(index);
            }
            return (position == CandleLabel.Position.BELOW ? serie.getLowTimeSerie() : serie.getHighTimeSerie()).getValue(index);
        }
    }

    /** Une série de bougies, ou une ou plusieurs courbes. */
    private record Panel(String axisLabel, List<Track> tracks, List<ChartLevel> levels) {
    }

    public CandleChart(String title) {
        this.title = Objects.requireNonNull(title, "title must not be null");
    }

    /**
     * Ajoute un panneau. Une annotation dont le timestamp est la date d'une bougie se pose sur elle ; sinon, le
     * timestamp est un instant, et elle se pose sur la bougie en cours ou, marché fermé, sur la précédente
     * (voir {@link CandleTimeGrid#floorIndex}).
     *
     * @throws IllegalArgumentException si la série est vide, n'a pas l'unité de temps des précédentes, ou si une
     *                                  annotation tombe avant sa première bougie ou après la clôture de la dernière
     */
    public CandleChart add(CandleTimeSerie serie, List<CandleLabel> labels) {
        Objects.requireNonNull(serie, "serie must not be null");
        Objects.requireNonNull(labels, "labels must not be null");
        log.trace("{} addStart serie={} labels={}", LOG_TAG, name(serie), labels.size());
        panels.add(new Panel(name(serie), List.of(track(serie, labels, null)), List.of()));
        return this;
    }

    /**
     * Ajoute un panneau de courbes qui partagent la même échelle. Les annotations suivent les règles de {@link #add}.
     *
     * @param axisLabel nom de l'échelle
     * @param lines     courbes, au moins une, chacune non vide
     * @param levels    niveaux horizontaux, éventuellement aucun
     * @throws IllegalArgumentException si {@code lines} est vide, et dans les cas de {@link #add}
     */
    public CandleChart addLines(String axisLabel, List<ChartLine> lines, List<ChartLevel> levels) {
        Objects.requireNonNull(axisLabel, "axisLabel must not be null");
        Objects.requireNonNull(lines, "lines must not be null");
        Objects.requireNonNull(levels, "levels must not be null");
        log.trace("{} addLinesStart axisLabel={} lines={} levels={}", LOG_TAG, axisLabel, lines.size(), levels.size());
        if (lines.isEmpty()) {
            log.error("{} invalidArgument reason=noLine axisLabel={}", LOG_TAG, axisLabel);
            throw new IllegalArgumentException("A line panel needs at least one line");
        }
        requireSameTimeFrame(lines);
        panels.add(new Panel(axisLabel, lines.stream().map(line -> track(line.serie(), line.labels(), line)).toList(), List.copyOf(levels)));
        return this;
    }

    private static void requireSameTimeFrame(List<ChartLine> lines) {
        if (lines.stream().map(line -> line.serie().getTimeFrame()).distinct().count() > 1) {
            log.error("{} invalidArgument reason=mixedTimeFramesInPanel", LOG_TAG);
            throw new IllegalArgumentException("All series of a chart must share the same time frame");
        }
    }

    /** Vérifie l'unité de temps et la place de chaque annotation. */
    private Track track(CandleTimeSerie serie, List<CandleLabel> labels, ChartLine line) {
        if (!panels.isEmpty() && firstSerie().getTimeFrame() != serie.getTimeFrame()) {
            log.error("{} invalidArgument reason=mixedTimeFrames expected={} actual={}",
                    LOG_TAG, firstSerie().getTimeFrame(), serie.getTimeFrame());
            throw new IllegalArgumentException("All series of a chart must share the same time frame");
        }
        Track track = new Track(serie, commonDates(serie), List.copyOf(labels), line);
        track.labels().forEach(label -> candleIndex(track, label));
        return track;
    }

    private CandleTimeSerie firstSerie() {
        return panels.getFirst().tracks().getFirst().serie();
    }

    /** Enregistre le graphique en PNG, à une taille adaptée au nombre de panneaux. */
    public void save(Path file) throws IOException {
        save(file, DEFAULT_WIDTH, DEFAULT_PANEL_HEIGHT * Math.max(1, panels.size()));
    }

    /** Enregistre le graphique en PNG et crée au besoin le dossier de destination. Dimensions en pixels. */
    public void save(Path file, int width, int height) throws IOException {
        Objects.requireNonNull(file, "file must not be null");
        log.trace("{} saveStart file={} width={} height={}", LOG_TAG, file, width, height);
        if (width <= 0 || height <= 0) {
            log.error("{} invalidArgument reason=nonPositiveSize width={} height={}", LOG_TAG, width, height);
            throw new IllegalArgumentException("width and height must be strictly positive");
        }
        JFreeChart chart = toJFreeChart();
        Files.createDirectories(file.toAbsolutePath().getParent());
        ChartUtils.saveChartAsPNG(file.toFile(), chart, width, height);
        log.debug("{} saveCompleted file={} panels={} width={} height={}", LOG_TAG, file, panels.size(), width, height);
    }

    /**
     * Graphique JFreeChart correspondant, pour l'afficher ou y ajouter ce que cette classe ne couvre pas.
     * L'abscisse est le rang de la date sur l'axe commun, à partir de 0.
     *
     * @throws IllegalStateException si aucune série n'a été ajoutée
     */
    public JFreeChart toJFreeChart() {
        if (panels.isEmpty()) {
            log.error("{} invalidState reason=noSerie title={}", LOG_TAG, title);
            throw new IllegalStateException("A chart needs at least one serie");
        }
        CandleTimeGrid axis = CandleTimeGrid.union(panels.stream().flatMap(panel -> panel.tracks().stream()).map(Track::dates).toList());
        CombinedDomainXYPlot plot = new CombinedDomainXYPlot(dateAxis(axis));
        plot.setGap(16);
        panels.forEach(panel -> plot.add(plot(panel, axis.grid())));

        JFreeChart chart = new JFreeChart(title, new Font(Font.SANS_SERIF, Font.BOLD, 18), plot, false);
        chart.setBackgroundPaint(Color.WHITE);
        // Place à droite pour la moitié de la dernière date.
        chart.setPadding(new RectangleInsets(8, 8, 8, 40));
        chart.getTitle().setPaint(INK);
        addLegend(chart);
        return chart;
    }

    /** Légende des panneaux à plusieurs courbes ; ailleurs, le nom de l'échelle suffit. */
    private void addLegend(JFreeChart chart) {
        LegendItemCollection items = new LegendItemCollection();
        panels.stream().filter(panel -> panel.tracks().size() > 1).flatMap(panel -> panel.tracks().stream()).map(Track::line)
                .forEach(line -> items.add(new LegendItem(line.name(), null, null, null,
                        new Line2D.Double(-12, 0, 12, 0), LINE_STROKE, line.color())));
        if (items.getItemCount() == 0) {
            return;
        }
        LegendTitle legend = new LegendTitle(() -> items);
        legend.setPosition(RectangleEdge.TOP);
        legend.setItemFont(LEGEND_FONT);
        legend.setItemPaint(INK);
        chart.addSubtitle(legend);
    }

    private static XYPlot plot(Panel panel, TimeGrid axis) {
        NumberAxis values = new NumberAxis(panel.axisLabel());
        values.setLabelPaint(INK);
        values.setTickLabelPaint(SECONDARY_INK);

        XYPlot plot = panel.tracks().getFirst().line() == null
                ? candlePlot(panel.tracks().getFirst(), values, axis)
                : linePlot(panel, values, axis);
        plot.setBackgroundPaint(Color.WHITE);
        plot.setOutlinePaint(GRID_COLOR);
        plot.setDomainGridlinePaint(GRID_COLOR);
        plot.setRangeGridlinePaint(GRID_COLOR);
        panel.tracks().forEach(track -> addLabels(plot, track, ranks(track, axis)));
        return plot;
    }

    /** Rang de chaque bougie sur l'axe commun. */
    private static int[] ranks(Track track, TimeGrid axis) {
        return IntStream.range(0, track.serie().size())
                .map(i -> axis.floorIndex(track.dates().grid().getTimeStamp(i)))
                .toArray();
    }

    private static XYPlot candlePlot(Track track, NumberAxis prices, TimeGrid axis) {
        prices.setAutoRangeIncludesZero(false);
        prices.setLowerMargin(PRICE_MARGIN);
        prices.setUpperMargin(PRICE_MARGIN);

        CandlestickRenderer renderer = new CandlestickRenderer();
        renderer.setUpPaint(UP_COLOR);
        renderer.setDownPaint(DOWN_COLOR);
        // Contour et mèches neutres : seul le corps porte le sens de la bougie.
        renderer.setSeriesPaint(0, SECONDARY_INK);
        renderer.setUseOutlinePaint(false);
        renderer.setDrawVolume(false);
        return new XYPlot(new CandleDataset(name(track.serie()), track.serie(), ranks(track, axis)), null, prices, renderer);
    }

    private static XYPlot linePlot(Panel panel, NumberAxis values, TimeGrid axis) {
        DefaultXYDataset dataset = new DefaultXYDataset();
        XYLineAndShapeRenderer renderer = new XYLineAndShapeRenderer(true, false);
        for (int i = 0; i < panel.tracks().size(); i++) {
            Track track = panel.tracks().get(i);
            // Clé par rang : deux courbes de même nom restent distinctes.
            dataset.addSeries(i, new double[][]{Arrays.stream(ranks(track, axis)).asDoubleStream().toArray(), track.line().values().toArray()});
            renderer.setSeriesPaint(i, track.line().color());
            renderer.setSeriesStroke(i, LINE_STROKE);
        }
        values.setRange(range(panel));

        XYPlot plot = new XYPlot(dataset, null, values, renderer);
        for (ChartLevel level : panel.levels()) {
            ValueMarker marker = new ValueMarker(level.value(), level.color(), LEVEL_STROKE);
            marker.setLabel(level.text());
            marker.setLabelFont(LEVEL_FONT);
            marker.setLabelPaint(SECONDARY_INK);
            marker.setLabelBackgroundColor(new Color(0, 0, 0, 0));
            marker.setLabelAnchor(RectangleAnchor.TOP_RIGHT);
            marker.setLabelTextAnchor(TextAnchor.BOTTOM_RIGHT);
            plot.addRangeMarker(marker, Layer.BACKGROUND);
        }
        return plot;
    }

    /** Étendue des courbes et des niveaux (JFreeChart ignore les niveaux), avec la marge des annotations. */
    private static Range range(Panel panel) {
        DoubleSummaryStatistics extent = DoubleStream.concat(
                panel.tracks().stream().flatMapToDouble(track -> Arrays.stream(track.line().values().toArray())),
                panel.levels().stream().mapToDouble(ChartLevel::value)).summaryStatistics();
        double margin = PRICE_MARGIN * (extent.getMax() - extent.getMin());
        // Courbe plate : une étendue nulle n'est pas une échelle.
        margin = margin > 0 ? margin : 1.0;
        return new Range(extent.getMin() - margin, extent.getMax() + margin);
    }

    /** Pose les annotations ; celles d'un même côté d'une même bougie s'empilent en s'éloignant du prix. */
    private static void addLabels(XYPlot plot, Track track, int[] ranks) {
        Map<List<Object>, Integer> stackSizes = new HashMap<>();
        for (CandleLabel label : track.labels()) {
            int index = candleIndex(track, label);
            int offset = LABEL_SPACING * (stackSizes.merge(List.of(index, label.position()), 1, Integer::sum) - 1);
            boolean below = label.position() == CandleLabel.Position.BELOW;
            double price = track.anchor(index, label.position());

            // Angle mesuré en coordonnées écran (y vers le bas) : +90° place le pied de la flèche sous la bougie.
            XYPointerAnnotation arrow = new XYPointerAnnotation(label.text(), ranks[index], price, below ? Math.PI / 2 : -Math.PI / 2);
            arrow.setTipRadius(4 + offset);
            arrow.setBaseRadius(4 + offset + ARROW_LENGTH);
            arrow.setLabelOffset(3);
            arrow.setTextAnchor(below ? TextAnchor.TOP_CENTER : TextAnchor.BOTTOM_CENTER);
            arrow.setArrowPaint(label.color());
            arrow.setArrowStroke(new BasicStroke(2f));
            arrow.setArrowLength(9);
            arrow.setArrowWidth(5);
            arrow.setFont(LABEL_FONT);
            arrow.setPaint(INK);
            arrow.setBackgroundPaint(LABEL_BACKGROUND);
            plot.addAnnotation(arrow);
        }
    }

    private NumberAxis dateAxis(CandleTimeGrid axis) {
        ZoneId zone = CandleTimestamps.readingZone(axis.timeFrame(), zone(firstSerie()));
        NumberAxis dates = new NumberAxis(axis.timeFrame().getLabel() + (zone.equals(ZoneOffset.UTC) ? "" : " (" + zone + ")"));
        dates.setStandardTickUnits(NumberAxis.createIntegerTickUnits());
        dates.setNumberFormatOverride(new DateOfRank(axis.grid(), DateTimeFormatter.ofPattern(axis.timeFrame().getStringFormat()).withZone(zone)));
        dates.setRange(-0.5, axis.grid().size() - 0.5);
        dates.setLabelPaint(SECONDARY_INK);
        dates.setTickLabelPaint(SECONDARY_INK);
        return dates;
    }

    /** Index de la bougie annotée ; la date exacte d'une bougie l'emporte sur la lecture comme instant. */
    private static int candleIndex(Track track, CandleLabel label) {
        CandleTimeGrid dates = track.dates();
        ZoneId zone = zone(track.serie());
        int exact = dates.grid().floorIndex(label.timestamp());
        if (exact >= 0 && dates.grid().getTimeStamp(exact) == label.timestamp()) {
            return exact;
        }
        int index = dates.floorIndex(label.timestamp(), zone);
        boolean afterLast = dates.lastClosedIndex(CandleTimestamps.toCommonTimestamp(label.timestamp(), dates.timeFrame(), zone))
                == dates.grid().size() - 1;
        if (index < 0 || afterLast) {
            log.error("{} invalidArgument reason=labelOutsideSerie serie={} text={} timestamp={}",
                    LOG_TAG, name(track.serie()), label.text(), label.timestamp());
            throw new IllegalArgumentException("Label '" + label.text() + "' at " + TimeTools.fromLongToInstant(label.timestamp())
                    + " is outside serie " + name(track.serie()));
        }
        return index;
    }

    /**
     * Dates communes de la série. En D et WK, celles d'un contexte sont déjà à minuit UTC et restent inchangées ; celles
     * d'un loader, à minuit local, sont converties.
     */
    private static CandleTimeGrid commonDates(CandleTimeSerie serie) {
        ZoneId zone = zone(serie);
        long[] dates = IntStream.range(0, serie.size())
                .mapToLong(serie::getTimestamp)
                .map(date -> isUtcMidnight(date) ? date : CandleTimestamps.toCommonTimestamp(date, serie.getTimeFrame(), zone))
                .toArray();
        return new CandleTimeGrid(new IrregularTimeGrid(dates), serie.getTimeFrame());
    }

    private static boolean isUtcMidnight(long timestamp) {
        return TimeTools.fromLongToZonedDateTime(timestamp, ZoneOffset.UTC).toLocalTime().toSecondOfDay() == 0;
    }

    // Une série anonyme (spread, série dérivée) n'a pas d'instrument.
    private static ZoneId zone(CandleTimeSerie serie) {
        return serie.getInstrument() == null ? ZoneOffset.UTC : serie.getInstrument().getZoneIdEnum().getZoneId();
    }

    private static String name(CandleTimeSerie serie) {
        return serie.getInstrument() == null ? "Série" : serie.getInstrument().getLabel();
    }

    /** Affiche la date qui correspond à un rang de l'axe. */
    private static final class DateOfRank extends NumberFormat {

        private final transient TimeGrid grid;
        private final transient DateTimeFormatter formatter;

        private DateOfRank(TimeGrid grid, DateTimeFormatter formatter) {
            this.grid = grid;
            this.formatter = formatter;
        }

        // Les bornes de l'axe dépassent d'un demi-rang la première et la dernière date : on les y ramène.
        @Override
        public StringBuffer format(double rank, StringBuffer buffer, FieldPosition position) {
            int index = (int) Math.clamp(Math.round(rank), 0, grid.size() - 1);
            return buffer.append(formatter.format(TimeTools.fromLongToInstant(grid.getTimeStamp(index))));
        }

        @Override
        public StringBuffer format(long rank, StringBuffer buffer, FieldPosition position) {
            return format((double) rank, buffer, position);
        }

        @Override
        public Number parse(String source, ParsePosition position) {
            throw new UnsupportedOperationException("Axis dates are display only");
        }
    }
}
