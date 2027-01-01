package org.fin.backtest;

import lombok.Getter;
import org.common.MutedLogs;
import org.fin.calendar.AlignerService;
import org.fin.candles.Candle;
import org.fin.context.*;
import org.fin.instruments.Instrument;
import org.fin.loading.DataLoader;
import org.fin.portfolio.WalletManager;
import org.fin.strategies.*;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class Backtest<T extends Calibration> {

    private static final Logger log = LoggerFactory.getLogger(Backtest.class);
    private static final String LOG_TAG = "[BACKTEST]";

    FullDataContext fullDataContext;
    /** Nombre minimal de bougies clôturées connues à {@code start}, avant la première décision. */
    static final int MIN_DATA = 250;
    /** Délai entre deux screens, en secondes : le screen est trop coûteux pour tourner à chaque bougie. */
    static final long SCREEN_PERIOD = Duration.ofDays(7).toSeconds();
    @Getter
    TimeFrame timeframe;
    @Getter
    long start;
    @Getter
    long end;
    private final Path chartDirectory;
    private final boolean muteLogs;
    private final Supplier<WalletManager> walletFactory;

    
    /** Backtest avec ses logs, voir {@link #Backtest(long, long, ImputationStrategy, List, List, TimeFrame, Path, boolean)}. */
    public Backtest(long start, long end, ImputationStrategy imputationStrategy, List<DataLoader> dataLoaders, List<Instrument> instruments, TimeFrame timeFrame, Path chartDirectory) throws DataContextException {
        this(start, end, imputationStrategy, dataLoaders, instruments, timeFrame, chartDirectory, false);
    }

    /** Backtest sans limite sur les positions, voir {@link #Backtest(long, long, ImputationStrategy, List, List, TimeFrame, Path, boolean, Supplier)}. */
    public Backtest(long start, long end, ImputationStrategy imputationStrategy, List<DataLoader> dataLoaders, List<Instrument> instruments, TimeFrame timeFrame, Path chartDirectory, boolean muteLogs) throws DataContextException {
        this(start, end, imputationStrategy, dataLoaders, instruments, timeFrame, chartDirectory, muteLogs, WalletManager::unlimited);
    }

    /**
     * @param chartDirectory dossier où enregistrer un graphique par deal, voir {@link DealCharts} ; null pour ne rien enregistrer
     * @param muteLogs       true pour couper tous les logs, erreurs comprises, pendant le chargement et {@link #execute}
     * @param walletFactory  crée le wallet de chaque {@link #execute}, toujours neuf : les positions encore ouvertes à la fin
     *                       d'une exécution ne doivent rien bloquer dans la suivante
     */
    public Backtest(long start, long end, ImputationStrategy imputationStrategy,  List<DataLoader> dataLoaders, List<Instrument> instruments, TimeFrame timeFrame, Path chartDirectory, boolean muteLogs, Supplier<WalletManager> walletFactory) throws DataContextException {
        // attention si entreprise dans des timeszone differntes
        this.start = start;
        this.end = end;
        this.chartDirectory = chartDirectory;
        this.timeframe = timeFrame;
        this.muteLogs = muteLogs;
        this.walletFactory = walletFactory;
        try (MutedLogs muted = muteLogs ? new MutedLogs() : null) {
            long startWithTrainset = trainingStart(start, instruments, timeFrame);
            fullDataContext = new FullDataContext(startWithTrainset, end,imputationStrategy, dataLoaders, instruments, List.of(timeFrame));
        }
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

    /** Contexte limité à la période du backtest, de start à end, sans l'historique chargé avant. */
    public DataContext getTradingContext() {
        return new SliceDataContext(start, end, fullDataContext);
    }

    /** Contexte complet, historique chargé avant start compris : il contient la bougie d'entrée d'un deal ouvert dès start. */
    public DataContext getFullContext() {
        return fullDataContext;
    }

    public StrategyBook<T> execute(Strategy<T> strategy) {
        try (MutedLogs muted = muteLogs ? new MutedLogs() : null) {
            return run(strategy);
        }
    }

    private StrategyBook<T> run(Strategy<T> strategy) {
        String strategyId = strategy.getClass().getSimpleName();
        StrategyBook<T> strategyBook = new StrategyBook<>();
        WalletManager wallet = walletFactory.get();
        StrategyRunner.Builder<T> builder = StrategyRunner.builder(strategy, strategyBook);

        Consumer<EntryDecision<T>> onEntryConsumer = entryDecision -> {
            DataContext subdataContext = new SliceDataContext(fullDataContext.getStart(), entryDecision.at(), fullDataContext);
            List<FilledLeg> legs = entryDecision.legs().stream().map(leg -> {
                return new FilledLeg(leg.instrument(), leg.side(), leg.quantityRatio(), subdataContext.getCandleTimeSerie(leg.instrument(), timeframe).getLast());
            }).toList();
            int number = strategyBook.getOpenPositions().size() + strategyBook.getClosePositions().size() + 1;
            OpenPosition<T>  openPosition = new OpenPosition<>(strategyId + "-" + number, strategyId, entryDecision.direction(), legs, entryDecision.at(), entryDecision.candidate().getCalibration());
            // Refusée, la paire reste candidate : elle sera reproposée à la bougie suivante.
            if (!isFunded(wallet.allocate(openPosition))) {
                return;
            }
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
            wallet.onClose(closePosition);
            logDeal(closePosition);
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
        saveCharts(strategy, strategyBook);
        return strategyBook;
    }

    /** Une mise partielle est refusée tant que la performance compte le même montant pour chaque deal : elle serait ignorée en silence. */
    private static boolean isFunded(double allocation) {
        if (allocation != 0 && allocation != 1) {
            log.error("{} invalidAllocation reason=notZeroOrOne allocation={}", LOG_TAG, allocation);
            throw new IllegalStateException("allocation must be 0 or 1, partial amounts are not supported yet: " + allocation);
        }
        return allocation == 1;
    }

    /**
     * Une ligne info pour le deal, avec son gain pondéré par les jambes et le motif de sortie, et le détail de chaque jambe en debug.
     * {@code graph} est le nom du PNG, enregistré seulement en fin de backtest ; none sans dossier de graphiques.
     */
    private void logDeal(ClosePosition<T> deal) {
        String entryDate = DealCharts.entryDate(deal);
        String graph = chartDirectory == null ? "none" : DealCharts.chartName(deal);
        String legs = deal.position().legs().stream()
                .map(leg -> leg.instrument().getTicker() + ":" + leg.side()).collect(Collectors.joining(","));
        log.info("{} dealClosed entryDate={} id={} legs={} return={} reason={} graph={}",
                LOG_TAG, entryDate, deal.position().id(), legs, format("%+.2f%%", 100 * deal.dealReturn()), deal.reason(), graph);
        deal.position().legs().forEach(leg -> log.debug("{} legClosed entryDate={} id={} instrument={} side={} entry={} exit={} return={} graph={}",
                LOG_TAG, entryDate, deal.position().id(), leg.instrument().getTicker(), leg.side(), format("%.2f", leg.entry().close()),
                format("%.2f", deal.exits().get(leg.instrument()).close()), format("%+.2f%%", 100 * deal.legReturn(leg)), graph));
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }

    /** Un échec de tracé ou d'écriture est loggé sans interrompre : le résultat du backtest ne doit pas être perdu pour une image. */
    private void saveCharts(Strategy<T> strategy, StrategyBook<T> strategyBook) {
        if (chartDirectory == null) {
            return;
        }
        try {
            DealCharts.save(chartDirectory, strategyBook.getClosePositions(), strategy, fullDataContext);
        } catch (IOException | RuntimeException e) {
            log.error("{} chartsNotSaved directory={}", LOG_TAG, chartDirectory, e);
        }
    }

}
