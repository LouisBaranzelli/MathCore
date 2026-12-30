package org.fin.backtest;

import org.fin.calendar.AlignerService;
import org.fin.context.CandleTimeGrid;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.ExitReason;
import org.fin.strategies.FilledLeg;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.descriptive.DescriptiveStatistics;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Résume dans les logs la performance d'une liste de deals clôturés, à partir de {@link ClosePosition#dealReturn()}.
 * Chaque deal compte autant, quelles que soient sa taille et sa durée.
 */
public final class DealPerformance {

    private static final Logger log = LoggerFactory.getLogger(DealPerformance.class);
    private static final String LOG_TAG = "[DEAL PERFORMANCE]";

    private DealPerformance() {
    }

    /**
     * Logge le nombre de deals, leur durée moyenne en périodes cotées du time frame (voir
     * {@link #holdingPeriods}), le gain moyen (%), la variance d'échantillon des gains (%²) et le ratio de Sharpe.
     * Le Sharpe est par deal : moyenne / écart-type, taux sans risque nul, non annualisé. Sous deux deals, la variance
     * n'est pas définie et n'est pas loggée ; à variance nulle, le Sharpe ne l'est pas non plus (NaN).
     * Les deals sont supposés tous du même time frame.
     * Un tableau donne enfin, pour chaque {@link ExitReason}, le nombre et la part (%) des deals sortis pour ce motif. Un
     * motif jamais rencontré y figure à 0 : son absence est une information.
     * Le tout forme un seul message, une ligne par thème.
     */
    public static void logSummary(List<? extends ClosePosition<?>> deals) {
        Objects.requireNonNull(deals, "deals must not be null");
        if (deals.isEmpty()) {
            log.info("{} dealSummary deals=0", LOG_TAG);
            return;
        }
        Vector returnsPct = new ArrayVector(deals.stream().mapToDouble(deal -> 100 * deal.dealReturn()).toArray());
        double mean = DescriptiveStatistics.mean(returnsPct);
        TimeFrame timeFrame = deals.getFirst().position().calibration().timeFrame();
        double meanPeriods = deals.stream().mapToInt(DealPerformance::holdingPeriods).average().orElseThrow();
        log.info("""
                        {} dealSummary
                          deals    deals={} timeFrame={} meanHoldingPeriods={}
                          result   meanReturnPct={}{}
                          exits    reason   {}
                                   deals    {}
                                   sharePct {}""", LOG_TAG,
                deals.size(), timeFrame, format("%.1f", meanPeriods),
                formatPct("%+.2f", mean), deals.size() == 1 ? "" : dispersion(returnsPct, mean),
                exitColumns(ExitReason::name),
                exitColumns(reason -> String.valueOf(count(deals, reason))),
                exitColumns(reason -> formatPct("%.1f", 100.0 * count(deals, reason) / deals.size())));
    }

    private static String dispersion(Vector returnsPct, double mean) {
        double variance = DescriptiveStatistics.variance(returnsPct);
        double sharpe = variance == 0 ? Double.NaN : mean / Math.sqrt(variance);
        return " variancePct2=" + format("%.4f", variance) + " sharpePerDeal=" + format("%.3f", sharpe);
    }

    /** Une colonne par motif de sortie, alignée à droite, assez large pour le nom du motif et pour « 100.0% ». */
    private static String exitColumns(Function<ExitReason, String> value) {
        return Arrays.stream(ExitReason.values())
                .map(reason -> String.format("%" + Math.max(6, reason.name().length()) + "s", value.apply(reason)))
                .collect(Collectors.joining(" "));
    }

    private static long count(List<? extends ClosePosition<?>> deals, ExitReason reason) {
        return deals.stream().filter(deal -> deal.reason() == reason).count();
    }

    /**
     * Nombre de bougies cotées de la bougie d'entrée (exclue) à la bougie de sortie (incluse), d'après le calendrier
     * des bourses : ni nuits, ni week-ends, ni jours fériés. Une période compte si toutes les jambes cotent.
     */
    private static int holdingPeriods(ClosePosition<?> deal) {
        TimeFrame timeFrame = deal.position().calibration().timeFrame();
        FilledLeg leg = deal.position().legs().getFirst();
        long entry = leg.entry().timestamp();
        long exit = deal.exits().get(leg.instrument()).timestamp();
        // Une semaine de marge : les dates D et WK sont à minuit UTC, donc la veille à New York.
        long margin = Duration.ofDays(7).toSeconds();
        TimeGrid grid = CandleTimeGrid.intersection(deal.position().legs().stream()
                .map(FilledLeg::instrument)
                .map(instrument -> new CandleTimeGrid(AlignerService.getExpectedGrid(instrument, timeFrame, entry - margin, exit + margin), timeFrame))
                .toList()).grid();
        return grid.floorIndex(exit) - grid.floorIndex(entry);
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }

    /** Avec le signe %, sauf pour NaN. */
    private static String formatPct(String pattern, double pct) {
        return Double.isNaN(pct) ? "NaN" : format(pattern, pct) + "%";
    }
}
