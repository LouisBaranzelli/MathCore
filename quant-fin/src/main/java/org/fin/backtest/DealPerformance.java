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
import java.util.List;
import java.util.Locale;
import java.util.Objects;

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
     * Logge ensuite, pour chaque {@link ExitReason}, le nombre et la part (%) des deals sortis pour ce motif.
     */
    public static void logSummary(List<? extends ClosePosition<?>> deals) {
        Objects.requireNonNull(deals, "deals must not be null");
        if (deals.isEmpty()) {
            log.info("{} dealSummary deals=0", LOG_TAG);
            return;
        }
        logReturns(deals);
        logExitReasons(deals);
    }

    private static void logReturns(List<? extends ClosePosition<?>> deals) {
        Vector returnsPct = new ArrayVector(deals.stream().mapToDouble(deal -> 100 * deal.dealReturn()).toArray());
        double mean = DescriptiveStatistics.mean(returnsPct);
        TimeFrame timeFrame = deals.getFirst().position().calibration().timeFrame();
        double meanPeriods = deals.stream().mapToInt(DealPerformance::holdingPeriods).average().orElseThrow();
        if (deals.size() == 1) {
            log.info("{} dealSummary deals=1 timeFrame={} meanHoldingPeriods={} meanReturnPct={}", LOG_TAG, timeFrame, format("%.1f", meanPeriods), format("%+.2f", mean));
            return;
        }
        double variance = DescriptiveStatistics.variance(returnsPct);
        double sharpe = variance == 0 ? Double.NaN : mean / Math.sqrt(variance);
        log.info("{} dealSummary deals={} timeFrame={} meanHoldingPeriods={} meanReturnPct={} variancePct2={} sharpePerDeal={}", LOG_TAG,
                deals.size(), timeFrame, format("%.1f", meanPeriods), format("%+.2f", mean), format("%.4f", variance), format("%.3f", sharpe));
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

    /** Un motif jamais rencontré est loggé à 0 % : son absence est une information. */
    private static void logExitReasons(List<? extends ClosePosition<?>> deals) {
        for (ExitReason reason : ExitReason.values()) {
            long count = deals.stream().filter(deal -> deal.reason() == reason).count();
            log.info("{} exitReason reason={} deals={} sharePct={}", LOG_TAG, reason, count, format("%.1f", 100.0 * count / deals.size()));
        }
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }
}
