package org.fin.backtest;

import org.fin.context.DataContext;
import org.fin.instruments.Instrument;
import org.fin.strategies.Candidate;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.pairs.PairReliability;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.fin.strategies.pairs.PairTradingStrategy;
import org.fin.strategies.pairs.PairValidity;
import org.math.optimizer.GridSearchOptimizer;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.modelselection.InformationCriterion;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Coût d'un réglage des stops du pairs trading, à minimiser avec {@link GridSearchOptimizer} : l'opposé du Sharpe
 * annualisé, frais déduits, du backtest fait avec ces stops.
 * <p>
 * Le screen ne dépend pas des stops et prend presque tout le temps de calcul : le premier réglage le calcule, les
 * suivants le relisent. Une instance garde donc les mêmes données et la même significance, et sert à un seul thread.
 */
public final class PairStrategyGridSearch implements Function<Vector, Double> {

    private static final Logger log = LoggerFactory.getLogger(PairStrategyGridSearch.class);
    private static final String LOG_TAG = "[PAIR STRATEGY GRID SEARCH]";

    private final List<Instrument> instruments;
    private final Backtest<PairTradingCalibration> backtest;
    private final double significance;
    private final double amountPerDeal;
    private final double costRate;
    /** Candidats de chaque screen, par fin de contexte. */
    private final Map<Long, List<Candidate<PairTradingCalibration>>> screens = new HashMap<>();

    /**
     * @param instruments   univers de la stratégie, présent dans {@code backtest}
     * @param backtest      données et période, sans dossier de graphiques : {@link #apply} rejoue toute la période
     * @param significance  seuil de la p-value du test de cointégration
     * @param amountPerDeal montant investi par deal, &gt; 0
     * @param costRate      frais par ordre, en fraction du montant de l'ordre (0,001 = 0,1 %)
     */
    public PairStrategyGridSearch(List<Instrument> instruments, Backtest<PairTradingCalibration> backtest,
                                  double significance, double amountPerDeal, double costRate) {
        this.instruments = List.copyOf(instruments);
        this.backtest = backtest;
        this.significance = significance;
        this.amountPerDeal = amountPerDeal;
        this.costRate = costRate;
    }

    /**
     * @param stops zStop (rupture) puis maxDriftScore (dérive), voir {@link PairValidity}
     * @return −Sharpe, NaN s'il n'est pas défini (aucun deal)
     */
    @Override
    public Double apply(Vector stops) {
        StrategyBook<PairTradingCalibration> book = backtest.execute(new SharedScreenStrategy(stops));
        double sharpe = StrategyPerformance.sharpe(book, backtest.getFullContext(), backtest.getStart(), amountPerDeal, costRate);
        log.info("{} stopsTested zStop={} maxDriftScore={} closedDeals={} openDeals={} sharpe={}", LOG_TAG, stops.getValue(0),
                stops.getValue(1), book.getClosePositions().size(), book.getOpenPositions().size(), String.format(Locale.ROOT, "%.3f", sharpe));
        return -sharpe;
    }

    /** Stratégie avec ces stops, dont le screen d'une date n'est calculé qu'une fois pour tous les réglages. */
    private final class SharedScreenStrategy extends PairTradingStrategy {

        private SharedScreenStrategy(Vector stops) {
            super(instruments, significance, InformationCriterion.BIC, DEFAULT_ENTRY_Z_SCORE, DEFAULT_MIN_HALF_LIVES_IN_SAMPLE,
                    DEFAULT_CONTROL_SHARE, new PairReliability(), new PairValidity(stops.getValue(0), 10, stops.getValue(1), 2, 2));
        }

        @Override
        public List<Candidate<PairTradingCalibration>> screen(DataContext context) {
            return screens.computeIfAbsent(context.getEnd(), end -> super.screen(context));
        }
    }
}
