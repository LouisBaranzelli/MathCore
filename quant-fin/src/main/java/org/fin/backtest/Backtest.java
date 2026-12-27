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

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class Backtest<T extends Calibration> {

    FullDataContext fullDataContext;
    /** Nombre minimal de bougies clôturées connues à {@code start}, avant la première décision. */
    static final int MIN_DATA = 250;
    /** Délai entre deux screens, en secondes : le screen est trop coûteux pour tourner à chaque bougie. */
    static final long SCREEN_PERIOD = Duration.ofDays(7).toSeconds();
    TimeFrame timeframe;
    long start;
    long end;

    
    public Backtest(long start, long end, ImputationStrategy imputationStrategy,  List<DataLoader> dataLoaders, List<Instrument> instruments, TimeFrame timeFrame) throws DataContextException {
        // attention si entreprise dans des timeszone differntes
        this.start = start;
        this.end = end;
        this.timeframe = timeFrame;
        long startWithTrainset = trainingStart(start, instruments, timeFrame);
        fullDataContext = new FullDataContext(startWithTrainset, end,imputationStrategy, dataLoaders, instruments, List.of(timeFrame));
    }

    /**
     * Début du chargement qui donne au moins {@link #MIN_DATA} bougies clôturées à {@code start}. Compte les dates où
     * tous les instruments cotent, comme le contexte : ni week-ends, ni nuits, ni jours fériés.
     */
    private static long trainingStart(long start, List<Instrument> instruments, TimeFrame timeFrame) {
        long day = Duration.ofDays(1).toSeconds();
        // Au moins une semaine, pour ne pas tomber sur une fenêtre sans aucune séance.
        long step = Math.max(MIN_DATA * timeFrame.getDuration().toSeconds(), 7 * day);
        long from = start;
        CandleTimeGrid history;
        int last;
        do {
            from -= step;
            long windowStart = from;
            history = CandleTimeGrid.intersection(instruments.stream()
                    .map(instrument -> new CandleTimeGrid(AlignerService.getExpectedGrid(instrument, timeFrame, windowStart, start), timeFrame))
                    .toList());
            last = history.lastClosedIndex(start);
        } while (last + 1 < MIN_DATA);
        // Une bougie D est datée à minuit UTC, après minuit à Paris : un jour de marge pour ne pas perdre la première.
        return history.grid().getTimeStamp(last + 1 - MIN_DATA) - day;
    }

    public StrategyBook<T> execute(Strategy<T> strategy) {
        String strategyId = strategy.getClass().getSimpleName();
        StrategyBook<T> strategyBook = new StrategyBook<>();
        StrategyRunner.Builder<T> builder = StrategyRunner.builder(strategy, strategyBook);

        Consumer<EntryDecision<T>> onEntryConsumer = entryDecision -> {
            DataContext subdataContext = new SliceDataContext(fullDataContext.getStart(), entryDecision.at(), fullDataContext);
            List<FilledLeg> legs = entryDecision.legs().stream().map(leg -> {
                return new FilledLeg(leg.instrument(), leg.side(), 1,  subdataContext.getCandleTimeSerie(leg.instrument(), timeframe).getLast());
            }).toList();
            int number = strategyBook.getOpenPositions().size() + strategyBook.getClosePositions().size() + 1;
            OpenPosition<T>  openPosition = new OpenPosition<>(strategyId + "-" + number, strategyId, entryDecision.direction(), legs, entryDecision.at(), entryDecision.candidate().getCalibration());
            strategyBook.open(openPosition);
            // ajouter une trace du logger
        };

        Consumer<ExitDecision<T>> exitDecisionConsumer = exitDecision -> {
            DataContext subdataContext = new SliceDataContext(fullDataContext.getStart(), exitDecision.at(), fullDataContext);
            Map<Instrument, Candle> exitCandles = exitDecision.position().legs().stream()
                    .collect(Collectors.toMap(
                            FilledLeg::instrument,
                            leg -> subdataContext.getCandleTimeSerie(leg.instrument(), timeframe).getLast()));
            ClosePosition<T> closePosition = new ClosePosition<>(exitDecision.position(), exitCandles, exitDecision.at(), exitDecision.reason());
            strategyBook.close(closePosition);
            //ajouter des log info
        };

        StrategyRunner<T> strategyRunner = builder.onEntry(onEntryConsumer).onExit(exitDecisionConsumer).build();
        CandleTimeGrid candleTimeGrid = fullDataContext.getTimeGrid(timeframe);
        // Première date à partir de start : aucune décision avant le début demandé.
        int indexStart = candleTimeGrid.grid().floorIndex(start - 1) + 1;
        long nextScreen = start;
        for (int i = indexStart; i < candleTimeGrid.grid().size(); i++){
            long now = candleTimeGrid.grid().getTimeStamp(i);
            DataContext sliceDataContext = new SliceDataContext(fullDataContext.getStart(), now, fullDataContext);
            if (now >= nextScreen) {
                strategyRunner.screen(sliceDataContext);
                nextScreen = now + SCREEN_PERIOD;
            }
            strategyRunner.execute(sliceDataContext);
        }
        return strategyBook;
    }

}
