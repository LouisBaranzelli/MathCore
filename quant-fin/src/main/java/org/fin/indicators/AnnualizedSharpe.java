package org.fin.indicators;

import org.math.vector.Vector;
import org.series.timegrid.TimeGrid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.descriptive.DescriptiveStatistics;

import java.time.Duration;
import java.util.Objects;

/** Ratio de Sharpe annualisé d'une série observée de rendements ou de gains, taux sans risque nul. */
public final class AnnualizedSharpe {

    private static final Logger log = LoggerFactory.getLogger(AnnualizedSharpe.class);
    private static final String LOG_TAG = "[ANNUALIZED SHARPE]";

    private static final double SECONDS_PER_YEAR = Duration.ofDays(1).toSeconds() * 365.25;

    private AnnualizedSharpe() {
    }

    /**
     * Moyenne / écart-type × √(rendements par an), le nombre de rendements par an étant mesuré sur {@code grid} :
     * environ 252 en {@code D}. Suppose des rendements non autocorrélés. Sans unité : un montant fixe en facteur ne le change pas.
     *
     * @param returns un rendement par intervalle entre deux dates successives de {@code grid}, au moins deux
     * @return NaN à variance nulle
     */
    public static double of(Vector returns, TimeGrid grid) {
        Objects.requireNonNull(returns, "returns must not be null");
        Objects.requireNonNull(grid, "grid must not be null");
        if (returns.size() < 2 || returns.size() != grid.size() - 1) {
            log.error("{} invalidArgument reason=inconsistentSizes returns={} dates={}", LOG_TAG, returns.size(), grid.size());
            throw new IllegalArgumentException("at least two returns are required, one per interval of the grid");
        }
        double variance = DescriptiveStatistics.variance(returns);
        if (variance == 0) {
            return Double.NaN;
        }
        double years = (grid.getTimeStamp(grid.size() - 1) - grid.getTimeStamp(0)) / SECONDS_PER_YEAR;
        double returnsPerYear = returns.size() / years;
        return DescriptiveStatistics.mean(returns) / Math.sqrt(variance) * Math.sqrt(returnsPerYear);
    }
}
