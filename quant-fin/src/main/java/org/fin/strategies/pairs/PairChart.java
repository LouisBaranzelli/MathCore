package org.fin.strategies.pairs;

import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.chart.CandleChart;
import org.fin.chart.CandleLabel;
import org.fin.chart.ChartLevel;
import org.fin.chart.ChartLine;
import org.fin.context.DataContext;
import org.fin.instruments.Instrument;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.DealChart;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.Side;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;

import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * Graphique d'un deal de paire, avec α, β et σ figés à l'entrée comme la stratégie les a suivis :
 * <ol>
 *     <li>la jambe dependent et son prix d'équilibre α + β·P(hedge), dans la même unité : l'écart vertical entre les
 *     deux courbes est le spread ;</li>
 *     <li>le z-score du spread, avec les seuils d'entrée et de rupture.</li>
 * </ol>
 * Un indice base 100 à l'entrée ferait au contraire se croiser les jambes là où le spread est le plus écarté.
 */
final class PairChart {

    private static final Color DEPENDENT_COLOR = new Color(0x257DE0);
    private static final Color HEDGE_COLOR = new Color(0xF47230);
    private static final Color SPREAD_COLOR = new Color(0x6A4CE2);
    private static final Color EQUILIBRIUM_COLOR = new Color(0x666666);
    private static final Color ENTRY_COLOR = new Color(0x9A9A9A);
    private static final Color STOP_COLOR = new Color(0xE34948);

    /** z-score du spread à la clôture de chaque bougie de {@code dates}. */
    private record Spread(CandleTimeSerie dates, Vector zScores) {

        private double at(long timestamp) {
            int index = IntStream.range(0, dates.size()).filter(i -> dates.getTimestamp(i) == timestamp).findFirst().orElseThrow();
            return zScores.getValue(index);
        }
    }

    private PairChart() {
    }

    static CandleChart of(ClosePosition<PairTradingCalibration> deal, DataContext context, double entryZScore, double zStop) {
        PairTradingCalibration calibration = deal.position().calibration();
        CandleTimeSerie dependent = DealChart.window(deal, calibration.dependent(), context);
        CandleTimeSerie hedge = DealChart.window(deal, calibration.hedge(), context);
        Vector y = dependent.getCloseTimeSerie().toVector();
        Vector x = hedge.getCloseTimeSerie().toVector();

        double[] equilibrium = Arrays.stream(x.toArray()).map(price -> calibration.alpha() + calibration.beta() * price).toArray();
        Spread spread = new Spread(dependent, new ArrayVector(IntStream.range(0, y.size())
                .mapToDouble(i -> calibration.zScore(y.getValue(i), x.getValue(i))).toArray()));
        String equilibriumName = String.format(Locale.ROOT, "Équilibre : %.4g %s %.4g × %s", calibration.alpha(),
                calibration.beta() < 0 ? "−" : "+", Math.abs(calibration.beta()), calibration.hedge().getLabel());

        return new CandleChart(DealChart.title(deal))
                .addLines("Prix (échelle : " + calibration.dependent().getLabel() + ")", List.of(
                        new ChartLine(calibration.dependent().getLabel(), dependent, y, DEPENDENT_COLOR, legLabels(deal, spread, calibration.dependent())),
                        new ChartLine(equilibriumName, hedge, new ArrayVector(equilibrium), HEDGE_COLOR, legLabels(deal, spread, calibration.hedge()))),
                        List.of())
                .addLines("Spread (z)", List.of(
                        new ChartLine("Spread (z)", dependent, spread.zScores(), SPREAD_COLOR, spreadLabels(deal, spread))),
                        levels(entryZScore, zStop));
    }

    /** Exécutions d'une jambe, avec leur prix réel et la variation signée à la sortie ; aucune si β = 0 l'a écartée. */
    private static List<CandleLabel> legLabels(ClosePosition<PairTradingCalibration> deal, Spread spread, Instrument instrument) {
        return deal.position().legs().stream()
                .filter(leg -> leg.instrument().equals(instrument))
                .findFirst()
                .map(leg -> List.of(
                        legLabel(deal, spread, leg, leg.entry(), leg.side() == Side.LONG, ""),
                        legLabel(deal, spread, leg, deal.exits().get(instrument), leg.side() == Side.SHORT,
                                String.format(Locale.ROOT, " (%+.1f %%)", 100 * deal.legReturn(leg)))))
                .orElse(List.of());
    }

    /** La couleur dit achat ou vente ; le côté dit quelle courbe est au-dessus de l'autre, pour que les flèches ne se croisent pas. */
    private static CandleLabel legLabel(ClosePosition<PairTradingCalibration> deal, Spread spread, FilledLeg leg, Candle execution,
                                        boolean buy, String suffix) {
        boolean dependentAbove = spread.at(execution.timestamp()) > 0;
        boolean isDependent = leg.instrument().equals(deal.position().calibration().dependent());
        CandleLabel.Position position = isDependent == dependentAbove ? CandleLabel.Position.ABOVE : CandleLabel.Position.BELOW;
        String text = String.format(Locale.ROOT, "%s %s à %.2f%s", buy ? "Achat" : "Vente", leg.instrument().getTicker(), execution.close(), suffix);
        return buy ? CandleLabel.buy(execution.timestamp(), text, position) : CandleLabel.sell(execution.timestamp(), text, position);
    }

    private static List<CandleLabel> spreadLabels(ClosePosition<PairTradingCalibration> deal, Spread spread) {
        FilledLeg leg = deal.position().legs().getFirst();
        return List.of(spreadLabel("Entrée", leg.entry().timestamp(), spread),
                spreadLabel("Sortie", deal.exits().get(leg.instrument()).timestamp(), spread));
    }

    /** Texte du côté opposé à l'équilibre, pour ne pas couvrir le chemin du retour vers 0. */
    private static CandleLabel spreadLabel(String event, long timestamp, Spread spread) {
        double z = spread.at(timestamp);
        return new CandleLabel(timestamp, String.format(Locale.ROOT, "%s z = %+.2f", event, z),
                z < 0 ? CandleLabel.Position.BELOW : CandleLabel.Position.ABOVE, SPREAD_COLOR);
    }

    private static List<ChartLevel> levels(double entryZScore, double zStop) {
        return List.of(
                new ChartLevel(zStop, "Rupture", STOP_COLOR),
                new ChartLevel(entryZScore, "Seuil d'entrée", ENTRY_COLOR),
                new ChartLevel(0, "Équilibre", EQUILIBRIUM_COLOR),
                new ChartLevel(-entryZScore, "Seuil d'entrée", ENTRY_COLOR),
                new ChartLevel(-zStop, "Rupture", STOP_COLOR));
    }
}
