package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.context.DataContext;
import org.fin.context.SyntheticContexts;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.jfree.chart.annotations.XYPointerAnnotation;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.XYPlot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Graphique par défaut d'un deal LONG (achat de TotalEnergies, vente de BNP) sur 100 bougies D synthétiques. */
@DisplayName("DealChart : graphique par défaut d'un deal")
class DealChartTest {

    private static final int SIZE = 100;
    private static final DataContext CONTEXT = SyntheticContexts.cointegrated(Stock.TTE, Stock.BNP, SIZE, 0, 1, 0.8, 1L);

    /** Fenêtre de l'indice entrée - 20 à sortie + 20, bornée aux 100 bougies chargées. */
    @ParameterizedTest(name = "entrée {0}, sortie {1} : {2} bougies, achat au rang {3}")
    @CsvSource({"40, 50, 51, 20", "5, 10, 31, 5", "90, 99, 30, 20", "40, 40, 41, 20"})
    @DisplayName("La fenêtre déborde de 20 bougies avant et après, dans la limite des données")
    void shouldAddMarginAroundDeal(int entry, int exit, int expectedSize, double expectedEntryRank) {
        XYPlot panel = panels(deal(entry, exit)).getFirst();

        assertEquals(expectedSize, panel.getDataset().getItemCount(0));
        assertEquals(expectedEntryRank, arrows(panel).getFirst().getX());
    }

    @Test
    @DisplayName("La jambe LONG s'achète puis se vend, la jambe SHORT se vend puis se rachète")
    void shouldLabelEachLegInItsOwnDirection() {
        List<XYPlot> panels = panels(deal(40, 50));

        assertEquals(2, panels.size());
        assertEquals(List.of("Achat@20.0", "Vente@30.0"), labels(panels.get(0)));
        assertEquals(List.of("Vente@20.0", "Achat@30.0"), labels(panels.get(1)));
    }

    @Test
    @DisplayName("Le titre donne le motif de sortie")
    void shouldShowExitReasonInTitle() {
        assertEquals("Pairs LONG, sortie SELL_PRESSURE", DealChart.perLeg(deal(40, 50), CONTEXT).toJFreeChart().getTitle().getText());
    }

    /** Deal dont l'entrée et la sortie s'exécutent sur les bougies de ces index. */
    private static ClosePosition<PairTradingCalibration> deal(int entry, int exit) {
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "Pairs", Side.LONG,
                List.of(new FilledLeg(Stock.TTE, Side.LONG, 1, candle(Stock.TTE, entry)),
                        new FilledLeg(Stock.BNP, Side.SHORT, 1, candle(Stock.BNP, entry))),
                decisionTime(entry), new PairTradingCalibration(Stock.TTE, Stock.BNP, TimeFrame.D, 0.0, 1.0, 1.0, 5.0, 0L, 0.8));
        return new ClosePosition<>(position, Map.of(Stock.TTE, candle(Stock.TTE, exit), Stock.BNP, candle(Stock.BNP, exit)),
                decisionTime(exit), ExitReason.SELL_PRESSURE);
    }

    private static Candle candle(Instrument instrument, int index) {
        return CONTEXT.getCandleTimeSerie(instrument, TimeFrame.D).getCandle(index);
    }

    /** Clôture de la bougie : le lendemain à minuit UTC. */
    private static long decisionTime(int index) {
        return candle(Stock.TTE, index).timestamp() + 86_400;
    }

    private static List<XYPlot> panels(ClosePosition<?> deal) {
        CombinedDomainXYPlot plot = (CombinedDomainXYPlot) DealChart.perLeg(deal, CONTEXT).toJFreeChart().getXYPlot();
        return ((List<?>) plot.getSubplots()).stream().map(XYPlot.class::cast).toList();
    }

    private static List<XYPointerAnnotation> arrows(XYPlot panel) {
        return ((List<?>) panel.getAnnotations()).stream().map(XYPointerAnnotation.class::cast).toList();
    }

    private static List<String> labels(XYPlot panel) {
        return arrows(panel).stream().map(arrow -> arrow.getText() + "@" + arrow.getX()).toList();
    }
}
