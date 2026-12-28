package org.fin.indicators;

import org.fin.candles.CandleTimeSerie;
import org.fin.context.DataContext;
import org.fin.instruments.Instrument;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.descriptive.DescriptiveStatistics;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Résume dans les logs le marché formé par une liste d'instruments sur la période d'un {@link DataContext}, à partir
 * des rendements simples entre clôtures successives.
 */
public final class MarketSummary {

    private static final Logger log = LoggerFactory.getLogger(MarketSummary.class);
    private static final String LOG_TAG = "[MARKET SUMMARY]";

    /** Deux rendements, le minimum pour une variance d'échantillon. */
    private static final int MIN_CANDLES = 3;
    private static final double SECONDS_PER_YEAR = Duration.ofDays(1).toSeconds() * 365.25;

    private MarketSummary() {
    }

    /**
     * Logge, pour chaque unité de temps du contexte, une ligne par instrument puis une ligne pour le marché :
     * <ul>
     * <li>croissance (%) de la première à la dernière clôture de la période ;</li>
     * <li>variance d'échantillon des rendements par bougie (%²) ;</li>
     * <li>ratio de Sharpe annualisé, taux sans risque nul : moyenne / écart-type × √(bougies par an), le nombre de
     * bougies par an étant mesuré sur la période. NaN à variance nulle, peu parlant sur une période courte.</li>
     * </ul>
     * Le marché est le portefeuille équipondré des instruments, rééquilibré à chaque bougie. Sa variance est plus faible
     * que celle des instruments quand ceux-ci ne bougent pas ensemble. Les devises ne sont pas converties.
     *
     * @throws IllegalArgumentException si {@code instruments} est vide ou contient un instrument absent du contexte
     */
    public static void logSummary(List<? extends Instrument> instruments, DataContext context) {
        Objects.requireNonNull(instruments, "instruments must not be null");
        Objects.requireNonNull(context, "context must not be null");
        if (instruments.isEmpty()) {
            log.error("{} invalidArgument reason=noInstrument", LOG_TAG);
            throw new IllegalArgumentException("at least one instrument is required");
        }
        for (TimeFrame timeFrame : context.getTimeFrames()) {
            logSummary(instruments, context, timeFrame);
        }
    }

    private static void logSummary(List<? extends Instrument> instruments, DataContext context, TimeFrame timeFrame) {
        TimeGrid grid = context.getTimeGrid(timeFrame).grid();
        if (grid.size() < MIN_CANDLES) {
            log.warn("{} notEnoughCandles timeFrame={} candles={} required={}", LOG_TAG, timeFrame, grid.size(), MIN_CANDLES);
            return;
        }
        long first = grid.getTimeStamp(0);
        long last = grid.getTimeStamp(grid.size() - 1);
        double candlesPerYear = (grid.size() - 1) * SECONDS_PER_YEAR / (last - first);

        double[] marketReturns = new double[grid.size() - 1];
        for (Instrument instrument : instruments) {
            double[] returns = returns(context.getCandleTimeSerie(instrument, timeFrame));
            for (int i = 0; i < returns.length; i++) {
                marketReturns[i] += returns[i] / instruments.size();
            }
            Statistics statistics = Statistics.of(returns, candlesPerYear);
            log.info("{} instrumentSummary ticker={} timeFrame={} growthPct={} variancePct2={} sharpeAnnualized={}", LOG_TAG,
                    instrument.getTicker(), timeFrame, format("%+.2f", statistics.growthPct()),
                    format("%.4f", statistics.variancePct2()), format("%.3f", statistics.sharpe()));
        }
        Statistics market = Statistics.of(marketReturns, candlesPerYear);
        log.info("{} marketSummary instruments={} timeFrame={} firstCandle={} lastCandle={} candles={} growthPct={} variancePct2={} sharpeAnnualized={}", LOG_TAG,
                instruments.size(), timeFrame, Instant.ofEpochSecond(first), Instant.ofEpochSecond(last), grid.size(),
                format("%+.2f", market.growthPct()), format("%.4f", market.variancePct2()), format("%.3f", market.sharpe()));
    }

    /** Rendements simples entre clôtures successives, en fraction. */
    private static double[] returns(CandleTimeSerie serie) {
        double[] returns = new double[serie.size() - 1];
        for (int i = 0; i < returns.length; i++) {
            returns[i] = serie.getValue(i + 1) / serie.getValue(i) - 1;
        }
        return returns;
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }

    private record Statistics(double growthPct, double variancePct2, double sharpe) {

        private static Statistics of(double[] returns, double candlesPerYear) {
            double growth = 1;
            for (double value : returns) {
                growth *= 1 + value;
            }
            Vector returnsPct = new ArrayVector(returns).multiply(100);
            double variance = DescriptiveStatistics.variance(returnsPct);
            double sharpe = variance == 0 ? Double.NaN
                    : DescriptiveStatistics.mean(returnsPct) / Math.sqrt(variance) * Math.sqrt(candlesPerYear);
            return new Statistics(100 * (growth - 1), variance, sharpe);
        }
    }
}
