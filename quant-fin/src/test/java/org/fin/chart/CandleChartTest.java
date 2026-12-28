package org.fin.chart;

import org.fin.candles.AnonymousCandleTimeSerie;
import org.fin.candles.CandleTimeSerie;
import org.fin.candles.CompositeCandleTimeSerie;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.jfree.chart.annotations.XYPointerAnnotation;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.XYPlot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.math.vector.ArrayVector;
import org.series.InvalidTimeSerieException;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.ImmutableDoubleTimeSerie;
import org.series.timeserie.TimeFrame;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Vérifie le placement des bougies, des dates et des annotations dans le graphique JFreeChart produit. Le rendu n'est
 * vérifié que par la présence des couleurs attendues dans l'image : l'esthétique se juge à l'œil.
 */
@DisplayName("CandleChart : bougies annotées")
class CandleChartTest {

    // Jeudi, vendredi, lundi et mardi : un week-end au milieu.
    private static final String[] DAYS = {"2023-02-16", "2023-02-17", "2023-02-20", "2023-02-21"};

    @TempDir
    Path directory;

    @BeforeAll
    static void headless() {
        System.setProperty("java.awt.headless", "true");
    }

    @Test
    @DisplayName("Chaque série a son panneau et le week-end ne laisse pas de trou")
    void shouldGiveOnePanelPerSerieWithoutWeekendGap() {
        CandleChart chart = new CandleChart("Paire").add(daily(Stock.TTE, DAYS), List.of()).add(daily(Stock.BNP, DAYS), List.of());

        assertEquals(2, plot(chart).getSubplots().size());
        assertEquals(List.of(0.0, 1.0, 2.0, 3.0), ranks(chart, 0));
        assertEquals("2023-02-20", date(chart, 2));
    }

    @Test
    @DisplayName("Un jour absent d'une série laisse sa place vide, les autres restent alignés")
    void shouldAlignSeriesWithDifferentDates() {
        CandleChart chart = new CandleChart("Paire")
                .add(daily(Stock.TTE, DAYS), List.of())
                .add(daily(Stock.AAPL, "2023-02-16", "2023-02-17", "2023-02-21"), List.of()); // lundi férié à New York

        assertEquals(List.of(0.0, 1.0, 3.0), ranks(chart, 1));
    }

    @ParameterizedTest(name = "fuseau des dates : {0}")
    @ValueSource(strings = {"UTC", "AMERICA_NEW_YORK"})
    @DisplayName("Une bougie D de New York garde son jour, datée à minuit UTC (contexte) ou à minuit local (loader)")
    void shouldKeepDayOfDailyCandles(ZoneIdEnum zone) {
        CandleTimeSerie serie = serie(Stock.AAPL, TimeFrame.D, dates(zone, "T00:00:00", DAYS));

        CandleChart chart = new CandleChart("AAPL").add(serie, List.of(CandleLabel.buy(serie.getTimestamp(1))));

        assertEquals("2023-02-17", date(chart, 1));
        assertEquals(1.0, arrows(chart).getFirst().getX());
    }

    @ParameterizedTest(name = "{0} à Paris : bougie {1}")
    @CsvSource({"2023-02-16T14:00:00, 0", "2023-02-18T14:00:00, 1", "2023-02-21T17:35:00, 3"})
    @DisplayName("Un instant se pose sur la bougie du jour, ou sur la précédente le week-end")
    void shouldPlaceInstantOnItsCandle(String instant, double expected) {
        CandleChart chart = new CandleChart("TTE").add(daily(Stock.TTE, DAYS), List.of(CandleLabel.sell(paris(instant))));

        assertEquals(expected, arrows(chart).getFirst().getX());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2023-02-15T14:00:00", "2023-02-22T09:00:00"})
    @DisplayName("Une annotation avant la première bougie ou après la dernière est refusée")
    void shouldRejectLabelOutsideSerie(String instant) {
        CandleChart chart = new CandleChart("TTE");
        List<CandleLabel> labels = List.of(CandleLabel.buy(paris(instant)));

        assertThrows(IllegalArgumentException.class, () -> chart.add(daily(Stock.TTE, DAYS), labels));
    }

    @Test
    @DisplayName("L'achat pointe le plus bas depuis le dessous, la vente le plus haut depuis le dessus")
    void shouldPointAtLowForBuyAndHighForSell() {
        CandleTimeSerie serie = daily(Stock.TTE, DAYS);
        List<CandleLabel> labels = List.of(CandleLabel.buy(serie.getTimestamp(0)), CandleLabel.sell(serie.getTimestamp(2)));

        List<XYPointerAnnotation> arrows = arrows(new CandleChart("TTE").add(serie, labels));

        assertEquals(serie.getCandle(0).low(), arrows.get(0).getY());
        assertEquals(Math.PI / 2, arrows.get(0).getAngle());
        assertEquals(serie.getCandle(2).high(), arrows.get(1).getY());
        assertEquals(-Math.PI / 2, arrows.get(1).getAngle());
    }

    @Test
    @DisplayName("Deux annotations du même côté d'une bougie s'empilent sans se recouvrir")
    void shouldStackLabelsOfSameCandle() {
        CandleTimeSerie serie = daily(Stock.TTE, DAYS);
        CandleLabel stop = new CandleLabel(serie.getTimestamp(1), "Stop", CandleLabel.Position.BELOW, Color.GRAY);

        List<XYPointerAnnotation> arrows = arrows(new CandleChart("TTE").add(serie, List.of(CandleLabel.buy(serie.getTimestamp(1)), stop)));

        assertTrue(arrows.get(1).getTipRadius() > arrows.get(0).getBaseRadius());
    }

    @Test
    @DisplayName("En HR, l'axe affiche l'heure de la bourse")
    void shouldShowExchangeTimeForIntraday() {
        CandleTimeSerie serie = serie(Stock.TTE, TimeFrame.HR, new IrregularTimeGrid(new long[]{paris("2023-02-16T09:00:00"), paris("2023-02-16T10:00:00")}));

        assertEquals("2023-02-16 09:00", date(new CandleChart("TTE").add(serie, List.of()), 0));
    }

    @Test
    @DisplayName("Deux unités de temps différentes ne partagent pas le même axe")
    void shouldRejectMixedTimeFrames() {
        CandleChart chart = new CandleChart("TTE").add(daily(Stock.TTE, DAYS), List.of());
        CandleTimeSerie weekly = serie(Stock.TTE, TimeFrame.WK, dates(ZoneIdEnum.UTC, "T00:00:00", "2023-02-17"));

        assertThrows(IllegalArgumentException.class, () -> chart.add(weekly, List.of()));
    }

    @Test
    @DisplayName("Le PNG est créé avec son dossier et contient bougies et flèches")
    void shouldSaveChart() throws IOException {
        Path file = directory.resolve("charts/tte.png");
        Color arrowColor = new Color(0x7A3DF0);
        CandleTimeSerie serie = daily(Stock.TTE, DAYS);

        new CandleChart("TTE")
                .add(serie, List.of(new CandleLabel(serie.getTimestamp(1), "Stop", CandleLabel.Position.ABOVE, arrowColor)))
                .save(file, 600, 400);

        BufferedImage image = ImageIO.read(file.toFile());
        assertEquals(600, image.getWidth());
        assertEquals(400, image.getHeight());
        assertTrue(contains(image, CandleChart.UP_COLOR));
        assertTrue(contains(image, arrowColor));
    }

    @Test
    @DisplayName("Une série sans instrument (spread) se dessine aussi")
    void shouldAcceptAnonymousSerie() throws InvalidTimeSerieException {
        TimeGrid grid = dates(ZoneIdEnum.UTC, "T00:00:00", DAYS);
        DoubleTimeSerie spread = new ImmutableDoubleTimeSerie(grid, new double[]{-1, 0, 1, 0});

        CandleChart chart = new CandleChart("Spread").add(new AnonymousCandleTimeSerie(TimeFrame.D, spread, spread, spread, spread, spread), List.of());

        assertEquals(4, ranks(chart, 0).size());
    }

    @Test
    @DisplayName("Un graphique sans série et une taille nulle sont refusés")
    void shouldRejectEmptyChartAndInvalidSize() {
        CandleChart empty = new CandleChart("Vide");
        CandleChart chart = new CandleChart("TTE").add(daily(Stock.TTE, DAYS), List.of());

        assertThrows(IllegalStateException.class, () -> empty.save(directory.resolve("vide.png")));
        assertThrows(IllegalArgumentException.class, () -> chart.save(directory.resolve("tte.png"), 0, 400));
    }

    /** Seuil à 10, loin des valeurs 1 à 4 : sans extension de l'échelle, il serait hors du panneau. */
    @Test
    @DisplayName("Les courbes d'un panneau partagent une échelle qui va jusqu'aux niveaux")
    void shouldDrawLinesOnSharedScaleIncludingLevels() {
        CandleTimeSerie serie = daily(Stock.TTE, DAYS);

        CandleChart chart = new CandleChart("Paire").addLines("z", List.of(line(serie, 1, 2, 3, 4), line(serie, 4, 3, 2, 1)),
                List.of(new ChartLevel(10, "Seuil", Color.RED)));

        assertEquals(2, panel(chart, 0).getDataset().getSeriesCount());
        assertEquals(3.0, panel(chart, 0).getDataset().getYValue(0, 2));
        assertTrue(panel(chart, 0).getRangeAxis().getRange().contains(10));
    }

    @Test
    @DisplayName("Une annotation de courbe pointe sa valeur et non le prix de la bougie")
    void shouldPointAtLineValue() {
        CandleTimeSerie serie = daily(Stock.TTE, DAYS);
        ChartLine line = new ChartLine("z", serie, new ArrayVector(new double[]{1, 2, 3, 4}), Color.BLUE, List.of(CandleLabel.buy(serie.getTimestamp(2))));

        XYPointerAnnotation arrow = arrows(new CandleChart("z").addLines("z", List.of(line), List.of())).getFirst();

        assertEquals(2.0, arrow.getX());
        assertEquals(3.0, arrow.getY());
    }

    @Test
    @DisplayName("Une courbe plate garde une échelle non nulle")
    void shouldAcceptFlatLine() {
        CandleChart chart = new CandleChart("Plat").addLines("z", List.of(line(daily(Stock.TTE, DAYS), 5, 5, 5, 5)), List.of());

        assertTrue(panel(chart, 0).getRangeAxis().getRange().getLength() > 0);
    }

    @Test
    @DisplayName("Un panneau sans courbe et une courbe d'une autre taille que sa série sont refusés")
    void shouldRejectEmptyPanelAndSizeMismatch() {
        CandleChart chart = new CandleChart("Vide");
        CandleTimeSerie serie = daily(Stock.TTE, DAYS);

        assertThrows(IllegalArgumentException.class, () -> chart.addLines("z", List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> line(serie, 1, 2));
    }

    @Test
    @DisplayName("Deux unités de temps ne se mélangent pas dans un panneau de courbes")
    void shouldRejectMixedTimeFramesInLinePanel() {
        CandleTimeSerie weekly = serie(Stock.TTE, TimeFrame.WK, dates(ZoneIdEnum.UTC, "T00:00:00", "2023-02-17"));
        List<ChartLine> lines = List.of(line(daily(Stock.TTE, DAYS), 1, 2, 3, 4), line(weekly, 1));
        CandleChart chart = new CandleChart("Mixte");

        assertThrows(IllegalArgumentException.class, () -> chart.addLines("z", lines, List.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    @DisplayName("Une annotation sans texte est refusée")
    void shouldRejectBlankText(String text) {
        assertThrows(IllegalArgumentException.class, () -> new CandleLabel(0L, text, CandleLabel.Position.ABOVE, Color.GRAY));
    }

    private static ChartLine line(CandleTimeSerie serie, double... values) {
        return new ChartLine("Courbe", serie, new ArrayVector(values), Color.BLUE, List.of());
    }

    private static CandleTimeSerie daily(Instrument instrument, String... days) {
        return serie(instrument, TimeFrame.D, dates(ZoneIdEnum.UTC, "T00:00:00", days));
    }

    private static TimeGrid dates(ZoneIdEnum zone, String time, String... days) {
        return new IrregularTimeGrid(Arrays.stream(days).mapToLong(day -> TimeTools.fromDateTimeStringToLong(day + time, zone)).toArray());
    }

    /** Bougies haussières autour de 100, une par date. */
    private static CandleTimeSerie serie(Instrument instrument, TimeFrame timeFrame, TimeGrid grid) {
        return new CompositeCandleTimeSerie(instrument, timeFrame,
                values(grid, 100), values(grid, 103), values(grid, 99), values(grid, 102), values(grid, 1000));
    }

    private static DoubleTimeSerie values(TimeGrid grid, double first) {
        try {
            return new ImmutableDoubleTimeSerie(grid, IntStream.range(0, grid.size()).mapToDouble(i -> first + i).toArray());
        } catch (InvalidTimeSerieException e) {
            throw new IllegalStateException(e);
        }
    }

    private static CombinedDomainXYPlot plot(CandleChart chart) {
        return (CombinedDomainXYPlot) chart.toJFreeChart().getXYPlot();
    }

    private static XYPlot panel(CandleChart chart, int index) {
        return (XYPlot) plot(chart).getSubplots().get(index);
    }

    private static List<Double> ranks(CandleChart chart, int index) {
        var dataset = panel(chart, index).getDataset();
        return IntStream.range(0, dataset.getItemCount(0)).mapToObj(i -> dataset.getXValue(0, i)).toList();
    }

    private static List<XYPointerAnnotation> arrows(CandleChart chart) {
        return ((List<?>) panel(chart, 0).getAnnotations()).stream().map(XYPointerAnnotation.class::cast).toList();
    }

    private static String date(CandleChart chart, int rank) {
        return ((NumberAxis) plot(chart).getDomainAxis()).getNumberFormatOverride().format(rank);
    }

    private static boolean contains(BufferedImage image, Color color) {
        return Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()))
                .anyMatch(pixel -> pixel == color.getRGB());
    }

    private static long paris(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.EUROPE_PARIS);
    }
}
