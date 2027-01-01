package org.fin.backtest;

import org.fin.instruments.Instrument;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.pairs.PairReliability;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.fin.strategies.pairs.PairTradingStrategy;
import org.fin.strategies.pairs.PairValidity;
import org.math.optimizer.GridSearchOptimizer;
import org.math.vector.Vector;
import org.statistics.modelselection.InformationCriterion;

import java.util.List;
import java.util.function.Function;

/**
 * Coût d'un réglage des stops du pairs trading, à minimiser avec {@link GridSearchOptimizer} : l'opposé du Sharpe
 * annualisé, frais déduits, du backtest fait avec ces stops.
 *
 * @param instruments   univers de la stratégie, présent dans {@code backtest}
 * @param backtest      données et période, sans dossier de graphiques : {@link #apply} relance un backtest complet
 * @param significance  seuil de la p-value du test de cointégration
 * @param amountPerDeal montant investi par deal, &gt; 0
 * @param costRate      frais par ordre, en fraction du montant de l'ordre (0,001 = 0,1 %)
 */
public record PairStrategyGridSearch(List<Instrument> instruments, Backtest<PairTradingCalibration> backtest,
                                     double significance, double amountPerDeal, double costRate)
        implements Function<Vector, Double> {

    /**
     * @param stops zStop (rupture) puis maxDriftScore (dérive), voir {@link PairValidity}
     * @return −Sharpe, NaN s'il n'est pas défini (aucun deal)
     */
    @Override
    public Double apply(Vector stops) {
        PairTradingStrategy strategy = new PairTradingStrategy(instruments,
                significance,
                InformationCriterion.BIC,
                PairTradingStrategy.DEFAULT_ENTRY_Z_SCORE,
                PairTradingStrategy.DEFAULT_MIN_HALF_LIVES_IN_SAMPLE,
                PairTradingStrategy.DEFAULT_CONTROL_SHARE,
                new PairReliability(),
                new PairValidity(stops.getValue(0), 10, stops.getValue(1), 2, 2));
        StrategyBook<PairTradingCalibration> book = backtest.execute(strategy);
        return -StrategyPerformance.sharpe(book, backtest.getFullContext(), backtest.getStart(), amountPerDeal, costRate);
    }
}
