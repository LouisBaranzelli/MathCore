package org.fin.backtest;

import org.fin.calendar.AlignerService;
import org.fin.context.*;
import org.fin.instruments.Instrument;
import org.fin.loading.DataLoader;
import org.fin.strategies.Calibration;
import org.fin.strategies.Strategy;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.StrategyRunner;
import org.series.TimeTools;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.function.Predicate;

public class Backtest<T extends Calibration> {

    FullDataContext fullDataContext;
    long MIN_DATA = 250;
    TimeFrame timeframe;

    public Backtest(long start, long end, ImputationStrategy imputationStrategy,  List<DataLoader> dataLoaders, List<Instrument> instruments, TimeFrame timeFrame) {


        // attention si entreprise dans des timeszone differntes
        Predicate<Long> timeGridValidDatePredicate = AlignerService.getValidDatePredicateBasedOnAligner(instruments.getFirst(), timeFrame);
        TimeGrid timeGridCalibration = TimeGridFactory.create(start, MIN_DATA, timeGridValidDatePredicate, timeFrame, instruments.getFirst().getZoneIdEnum().getZoneId());
        long trainingSetStartTime = timeGridCalibration.getTimeStamp(0);
        TimeGrid timeGridTest = TimeGridFactory.create(start, end, timeGridValidDatePredicate, timeFrame, instruments.getFirst().getZoneIdEnum().getZoneId());
        fullDataContext = new FullDataContext(trainingSetStartTime, end,imputationStrategy, dataLoaders, instruments, List.of(timeFrame));
        SliceDataContext sliceDataContext;
        for (int indexTime=0; indexTime < timeGridTest.size(); indexTime++){
           sliceDataContext = new SliceDataContext(trainingSetStartTime, timeGridTest.getTimeStamp(indexTime), fullDataContext);
        }
    }

//    public StrategyBook<T> execute(Strategy<T> strategy){
//        StrategyBook<T> strategyBook = new StrategyBook<>();
//        StrategyRunner.Builder<T> builder = StrategyRunner.builder(strategy, strategyBook);
//        StrategyRunner<T> strategyRunner = builder.build();
//        for (long i = MIN_DATA; i < fullDataContext.getSize(this.timeframe); i++)
//            long end = fullDataContext.getCandleTimeSerie().
//            DataContext sliceDataContextDataContext = new SliceDataContext(fullDataContext.getStart(), )
//    }

}
