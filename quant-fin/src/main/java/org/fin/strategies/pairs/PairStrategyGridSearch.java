package org.fin.strategies.pairs;

import org.fin.backtest.Backtest;
import org.fin.backtest.StrategyPerformance;
import org.fin.context.DataContext;
import org.fin.instruments.Instrument;
import org.fin.strategies.Calibration;
import org.fin.strategies.StrategyBook;
import org.math.vector.Vector;
import org.statistics.modelselection.InformationCriterion;

import java.util.List;
import java.util.function.Function;

public class PairStrategyGridSearch<T extends Calibration>(List<Instrument> instrumentList, Backtest<PairTradingCalibration> backtest) extends StrategyPerformance implements Function<Vector, Double> {

    @Override
    public Double apply(Vector vector) {

        PairTradingStrategy strategy = new PairTradingStrategy(instrumentList,
                PairTradingStrategy.DEFAULT_SIGNIFICANCE,
                InformationCriterion.BIC,
                PairTradingStrategy.DEFAULT_ENTRY_Z_SCORE,
                PairTradingStrategy.DEFAULT_MIN_HALF_LIVES_IN_SAMPLE,
                PairTradingStrategy.DEFAULT_CONTROL_SHARE,
                new PairReliability(), new PairValidity(vector.getValue(0),
                    10,
                    vector.getValue(1),
                    2, 2
        ));

        StrategyBook<PairTradingCalibration> book = backtest.execute(strategy);

        StrategyPerformance strategyPerformance = new StrategyPerformance(
                backtest().getFullContext(), backtest.getTimeframe(),
                backtest.getStart(), 1000.,0.0001
        );
        strategyPerformance.measure(book);
        return strategyPerformance.;
    }
}
