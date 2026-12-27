package org.fin.backtest;

import org.fin.calendar.AlignerService;
import org.fin.candles.Candle;
import org.fin.context.*;
import org.fin.instruments.Instrument;
import org.fin.loading.DataLoader;
import org.fin.strategies.*;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.series.timeserie.TimeFrame;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class Backtest<T extends Calibration> {

    FullDataContext fullDataContext;
    long MIN_DATA = 250;
    TimeFrame timeframe;
    long start;
    long end;

    
    public Backtest(long start, long end, ImputationStrategy imputationStrategy,  List<DataLoader> dataLoaders, List<Instrument> instruments, TimeFrame timeFrame) throws DataContextException {
        // attention si entreprise dans des timeszone differntes
        this.start = start;
        this.end = end;
        int numberValuesExpected  = TimeTools.getNumberValuesStartingFromEndBetween(start, end, timeFrame, ZoneIdEnum.UTC.getZoneId());
        double ratioWithTrainset = (numberValuesExpected + MIN_DATA) / (double) numberValuesExpected;
        long startWithTrainset = end - (long) ((end - start) * ratioWithTrainset);
        fullDataContext = new FullDataContext(startWithTrainset, end,imputationStrategy, dataLoaders, instruments, List.of(timeFrame));
    }

    public StrategyBook<T> execute(Strategy<T> strategy) {
        StrategyBook<T> strategyBook = new StrategyBook<>();
        StrategyRunner.Builder<T> builder = StrategyRunner.builder(strategy, strategyBook);

        Consumer<EntryDecision<T>> onEntryConsumer = entryDecision -> {
            DataContext subdataContext = new SliceDataContext(start, entryDecision.at(), fullDataContext);
            List<FilledLeg> legs = entryDecision.legs().stream().map(leg -> {
                return new FilledLeg(leg.instrument(), leg.side(), 1,  subdataContext.getCandleTimeSerie(leg.instrument(), timeframe).getLast());
            }).toList();
            OpenPosition<T>  openPosition = new OpenPosition<>("", "", entryDecision.direction(), legs, entryDecision.at(), entryDecision.candidate().getCalibration());
            strategyBook.open(openPosition);
            // ajouter une trace du logger
        };

        Consumer<ExitDecision<T>> exitDecisionConsumer = exitDecision -> {
            DataContext subdataContext = new SliceDataContext(start, exitDecision.at(), fullDataContext);
            Map<Instrument, Candle> exitCandles = exitDecision.position().legs().stream()
                    .collect(Collectors.toMap(
                            FilledLeg::instrument,
                            leg -> subdataContext.getCandleTimeSerie(leg.instrument(), timeframe).getLast()));
            ClosePosition<T> closePosition = new ClosePosition<>(exitDecision.position(), exitCandles, exitDecision.at(), exitDecision.reason());
            strategyBook.close(closePosition);
            //ajouter des log info
        };

        StrategyRunner<T> strategyRunner = builder.onEntry(onEntryConsumer).onExit().build();
        strategyRunner.
        CandleTimeGrid candleTimeGrid = fullDataContext.getTimeGrid(timeframe);
        DataContext sliceDataContextDataContext = null;
        int indexStart = candleTimeGrid.floorIndex(start, ZoneIdEnum.UTC.getZoneId());
        for (long i = indexStart; i < fullDataContext.getSize(this.timeframe); i++){
            sliceDataContextDataContext = new SliceDataContext(fullDataContext.getStart(), candleTimeGrid.grid().getTimeStamp(indexStart), fullDataContext);
            strategyRunner.execute(sliceDataContextDataContext);

        }


    }

}
