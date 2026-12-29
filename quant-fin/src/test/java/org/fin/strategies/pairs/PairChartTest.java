package org.fin.strategies.pairs;

import org.fin.candles.Candle;
import org.fin.context.DataContext;
import org.fin.context.SyntheticContexts;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.ExitReason;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.jfree.chart.annotations.XYPointerAnnotation;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.ValueMarker;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.ui.Layer;
import org.jfree.data.xy.XYDataset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.timeserie.TimeFrame;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Graphique d'un deal LONG spread (achat d'Air Liquide, vente de TotalEnergies) entré à la bougie 40 et sorti à la 50,
 * sur 100 bougies D synthétiques. La fenêtre commence à la bougie 20 : l'entrée est au rang 20, la sortie au rang 30.
 */
@DisplayName("Graphique d'un deal de paire")
class PairChartTest {

    private static final double ALPHA = 10.0;
    private static final double SIGMA = 2.0;
    private static final DataContext CONTEXT = SyntheticContexts.cointegrated(Stock.AI, Stock.TTE, 100, ALPHA, 1.5, 0.8, 1L);

    @Test
    @DisplayName("Les deux jambes partagent le premier panneau, le spread occupe le second")
    void shouldGroupLegsAndIsolateSpread() {
        List<XYPlot> panels = panels(1.5);

        assertEquals(2, panels.size());
        assertEquals(2, panels.get(0).getDataset().getSeriesCount());
        assertEquals(1, panels.get(1).getDataset().getSeriesCount());
    }

    @Test
    @DisplayName("L'écart entre les deux courbes, en σ, est le z-score du second panneau")
    void shouldShowSpreadAsGapBetweenLegs() {
        List<XYPlot> panels = panels(1.5);
        XYDataset legs = panels.get(0).getDataset();

        double gap = legs.getYValue(0, 20) - legs.getYValue(1, 20);

        assertEquals(gap / SIGMA, panels.get(1).getDataset().getYValue(0, 20), 1e-9);
        assertEquals(close(Stock.AI, 40) - ALPHA - 1.5 * close(Stock.TTE, 40), gap, 1e-9);
    }

    @Test
    @DisplayName("Les seuils d'entrée et de rupture de la stratégie sont tracés des deux côtés de l'équilibre")
    void shouldDrawStrategyThresholds() {
        Collection<?> markers = panels(1.5).get(1).getRangeMarkers(Layer.BACKGROUND);

        assertEquals(List.of(-4.0, -2.0, 0.0, 2.0, 4.0),
                markers.stream().map(marker -> ((ValueMarker) marker).getValue()).sorted().toList());
    }

    @Test
    @DisplayName("Chaque jambe porte son achat et sa vente, le spread son entrée et sa sortie")
    void shouldLabelExecutions() {
        List<XYPlot> panels = panels(1.5);
        List<XYPointerAnnotation> legs = arrows(panels.get(0));
        List<XYPointerAnnotation> spread = arrows(panels.get(1));

        assertEquals(List.of(20.0, 30.0, 20.0, 30.0), legs.stream().map(XYPointerAnnotation::getX).toList());
        assertTrue(legs.get(0).getText().startsWith("Achat " + Stock.AI.getTicker()));
        assertTrue(legs.get(2).getText().startsWith("Vente " + Stock.TTE.getTicker()));
        assertEquals(List.of(20.0, 30.0), spread.stream().map(XYPointerAnnotation::getX).toList());
        assertTrue(spread.get(0).getText().startsWith("Entrée z = "));
    }

    /** La courbe la plus haute porte son texte au-dessus : à la sortie, achat et vente ne se croisent pas. */
    @Test
    @DisplayName("Les flèches des deux jambes partent chacune de leur côté, à l'entrée comme à la sortie")
    void shouldNotCrossArrowsOfBothLegs() {
        List<XYPointerAnnotation> legs = arrows(panels(1.5).get(0));

        assertEquals(legs.get(0).getY() > legs.get(2).getY(), legs.get(0).getAngle() < 0);
        assertEquals(-legs.get(0).getAngle(), legs.get(2).getAngle());
        assertEquals(legs.get(1).getY() > legs.get(3).getY(), legs.get(1).getAngle() < 0);
        assertEquals(-legs.get(1).getAngle(), legs.get(3).getAngle());
    }

    /** β = 0 : la position n'a pas de jambe hedge, l'équilibre est la droite α. */
    @Test
    @DisplayName("Sans jambe hedge, le graphique se trace encore")
    void shouldDrawDealWithoutHedgeLeg() {
        List<XYPlot> panels = panels(0.0);

        assertEquals(2, arrows(panels.get(0)).size());
        assertEquals(ALPHA, panels.get(0).getDataset().getYValue(1, 20), 1e-9);
    }

    private static List<XYPlot> panels(double beta) {
        PairTradingCalibration calibration = new PairTradingCalibration(Stock.AI, Stock.TTE, TimeFrame.D, ALPHA, beta, SIGMA, 5.0, 0L, 0.8);
        List<FilledLeg> legs = calibration.legs(Side.LONG).stream()
                .map(leg -> new FilledLeg(leg.instrument(), leg.side(), 1, candle(leg.instrument(), 40))).toList();
        Map<Instrument, Candle> exits = legs.stream().map(FilledLeg::instrument)
                .collect(Collectors.toMap(instrument -> instrument, instrument -> candle(instrument, 50)));
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "Pairs", Side.LONG, legs, candle(Stock.AI, 41).timestamp(), calibration);
        ClosePosition<PairTradingCalibration> deal = new ClosePosition<>(position, exits, candle(Stock.AI, 51).timestamp(), ExitReason.SELL_PRESSURE);

        PairTradingStrategy strategy = new PairTradingStrategy(List.of(Stock.AI, Stock.TTE));
        CombinedDomainXYPlot plot = (CombinedDomainXYPlot) strategy.getGraph(deal, CONTEXT).toJFreeChart().getXYPlot();
        return ((List<?>) plot.getSubplots()).stream().map(XYPlot.class::cast).toList();
    }

    private static Candle candle(Instrument instrument, int index) {
        return CONTEXT.getCandleTimeSerie(instrument, TimeFrame.D).getCandle(index);
    }

    private static double close(Instrument instrument, int index) {
        return candle(instrument, index).close();
    }

    private static List<XYPointerAnnotation> arrows(XYPlot panel) {
        return ((List<?>) panel.getAnnotations()).stream().map(XYPointerAnnotation.class::cast).toList();
    }
}
