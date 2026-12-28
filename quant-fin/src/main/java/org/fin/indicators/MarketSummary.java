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
 * Résume dans les logs le marché formé par une liste d'instruments sur la période d'un {@link DataContext}. Le marché
 * est la moyenne des instruments : à chaque bougie, son rendement est la moyenne simple de leurs rendements.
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
     * Logge, pour chaque unité de temps du contexte, une ligne pour l'ensemble du marché :
     * <ul>
     * <li>croissance (%) : rendements du marché composés sur la période ;</li>
     * <li>variance d'échantillon des rendements du marché par bougie (%²) ;</li>
     * <li>ratio de Sharpe annualisé, taux sans risque nul : moyenne / écart-type × √(bougies par an), le nombre de
     * bougies par an étant mesuré sur la période. NaN à variance nulle, peu parlant sur une période courte.</li>
     * </ul>
     * C'est le portefeuille équipondré des instruments, rééquilibré à chaque bougie. Les devises ne sont pas converties.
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

        Vector returnsPct = marketReturns(instruments, context, timeFrame).multiply(100);
        double variance = DescriptiveStatistics.variance(returnsPct);
        double sharpe = variance == 0 ? Double.NaN
                : DescriptiveStatistics.mean(returnsPct) / Math.sqrt(variance) * Math.sqrt(candlesPerYear);
        log.info("{} marketSummary instruments={} timeFrame={} firstCandle={} lastCandle={} candles={} growthPct={} variancePct2={} sharpeAnnualized={}", LOG_TAG,
                instruments.size(), timeFrame, Instant.ofEpochSecond(first), Instant.ofEpochSecond(last), grid.size(),
                format("%+.2f", growthPct(returnsPct)), format("%.4f", variance), format("%.3f", sharpe));
    }

    /** Moyenne, à chaque bougie, des rendements simples des instruments entre clôtures successives, en fraction. */
    private static Vector marketReturns(List<? extends Instrument> instruments, DataContext context, TimeFrame timeFrame) {
        double[] returns = new double[context.getSize(timeFrame) - 1];
        for (Instrument instrument : instruments) {
            CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
            for (int i = 0; i < returns.length; i++) {
                returns[i] += (serie.getValue(i + 1) / serie.getValue(i) - 1) / instruments.size();
            }
        }
        return new ArrayVector(returns);
    }

    private static double growthPct(Vector returnsPct) {
        double growth = 1;
        for (int i = 0; i < returnsPct.size(); i++) {
            growth *= 1 + returnsPct.getValue(i) / 100;
        }
        return 100 * (growth - 1);
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }
}
