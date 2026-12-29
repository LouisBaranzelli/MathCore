package org.fin.strategies;

import org.fin.candles.CandleTimeSerie;
import org.fin.candles.SliceCompositeCandleTimeSerie;
import org.fin.chart.CandleChart;
import org.fin.chart.CandleLabel;
import org.fin.context.DataContext;
import org.fin.instruments.Instrument;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;

import java.util.List;

/** Graphique par défaut d'un deal clôturé, et briques communes aux graphiques propres à une stratégie. */
public final class DealChart {

    /** Nombre de bougies montrées avant l'entrée et après la sortie, dans la limite des données chargées. */
    public static final int MARGIN = 20;

    private DealChart() {
    }

    /** Un panneau de bougies par jambe, avec ses flèches d'achat et de vente. */
    public static CandleChart perLeg(ClosePosition<?> deal, DataContext context) {
        CandleChart chart = new CandleChart(title(deal));
        for (FilledLeg leg : deal.position().legs()) {
            // Les flèches se posent sur les bougies d'exécution, pas sur l'instant de décision, qui les suit.
            long entry = leg.entry().timestamp();
            long exit = deal.exits().get(leg.instrument()).timestamp();
            List<CandleLabel> labels = leg.side() == Side.LONG
                    ? List.of(CandleLabel.buy(entry), CandleLabel.sell(exit))
                    : List.of(CandleLabel.sell(entry), CandleLabel.buy(exit));
            chart.add(window(deal, leg.instrument(), context), labels);
        }
        return chart;
    }

    public static String title(ClosePosition<?> deal) {
        return deal.position().strategyId() + " " + deal.position().direction() + ", sortie " + deal.reason();
    }

    /**
     * Bougies de {@code instrument} autour du deal, de {@link #MARGIN} bougies avant la première entrée à {@link #MARGIN}
     * après la dernière sortie. La fenêtre est la même pour tous les instruments du contexte.
     */
    public static CandleTimeSerie window(ClosePosition<?> deal, Instrument instrument, DataContext context) {
        TimeFrame timeFrame = deal.position().calibration().timeFrame();
        TimeGrid grid = context.getTimeGrid(timeFrame).grid();
        long entry = deal.position().legs().stream().mapToLong(leg -> leg.entry().timestamp()).min().orElseThrow();
        long exit = deal.exits().values().stream().mapToLong(candle -> candle.timestamp()).max().orElseThrow();
        int first = Math.max(0, grid.floorIndex(entry) - MARGIN);
        int last = Math.min(grid.size() - 1, grid.floorIndex(exit) + MARGIN);
        return new SliceCompositeCandleTimeSerie(context.getCandleTimeSerie(instrument, timeFrame),
                grid.getTimeStamp(first), grid.getTimeStamp(last));
    }
}
