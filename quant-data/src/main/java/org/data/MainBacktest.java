package org.data;

import org.data.csv.CsvInstrumentDataBase;
import org.data.yahoofinance.YahooFinanceLoader;
import org.fin.backtest.Backtest;
import org.fin.backtest.DealPerformance;
import org.fin.backtest.StrategyPerformance;
import org.fin.context.DataContextException;
import org.fin.indicators.MarketSummary;
import org.fin.instruments.Field;
import org.fin.instruments.Instrument;
import org.fin.instruments.InstrumentService;
import org.fin.instruments.Zone;
import org.fin.portfolio.OneDealPerCompany;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.pairs.PairReliability;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.fin.strategies.pairs.PairTradingStrategy;
import org.fin.strategies.pairs.PairValidity;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.modelselection.InformationCriterion;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/** Backtest du pairs trading sur les actions d'un domaine dans une zone. Les paramètres se modifient à la main ci-dessous. */
public class MainBacktest {

    private static final Logger log = LoggerFactory.getLogger(MainBacktest.class);
    private static final String LOG_TAG = "[MAIN BACKTEST]";

    // --- Paramètres du backtest ---
    private static final String START_DATE = "2022-01-02";
    /** Dernier jour du backtest, inclus. */
    private static final String END_DATE = "2024-01-02";
    private static final TimeFrame TIME_FRAME = TimeFrame.D;
    private static final Zone ZONE = Zone.EUROPE;
    private static final Field FIELD = Field.BANKS;
    /** true pour couper tous les logs du chargement et du backtest ; les bilans de fin restent affichés. */
    private static final boolean MUTE_LOGS = false;

    // --- Mesure de la performance, sans effet sur les décisions ---
    /** Montant investi dans chaque deal, toutes jambes comprises. */
    private static final double AMOUNT_PER_DEAL = 1_000;
    /** Frais par ordre, en fraction du montant de l'ordre (0,001 = 0,1 %). Hypothèse à remplacer par le tarif du courtier. */
    private static final double COST_RATE = 0.001;

    // --- Dossiers ---
    private static final Path CSV_DIRECTORY = Path.of("C:\\Users\\baran\\Documents\\csv_files");
    /** Un graphique par deal ; null pour ne rien enregistrer. */
    private static final Path CHART_DIRECTORY = Path.of("C:\\Users\\baran\\Documents\\backtest_charts");

    public static void main(String[] args) throws DataContextException {
        long start = TimeTools.fromDayStringToLong(START_DATE, ZoneIdEnum.UTC);
        // Minuit UTC du lendemain : la bougie D du dernier jour est alors clôturée.
        long end = TimeTools.fromDayStringToLong(END_DATE, ZoneIdEnum.UTC) + Duration.ofDays(1).toSeconds();

        List<Instrument> instruments = InstrumentService.findByFieldAndZone(FIELD, ZONE);
        log.info("{} backtestStart zone={} field={} timeFrame={} start={} end={} instruments={}", LOG_TAG,
                ZONE, FIELD, TIME_FRAME, START_DATE, END_DATE, instruments);
        // Avant le chargement : un domaine de moins de deux actions est refusé tout de suite.
        PairTradingStrategy strategy = new PairTradingStrategy(instruments);
        strategy = new PairTradingStrategy(
                instruments,
                0.05,                             // significance : ADF à 1 %
                InformationCriterion.BIC,
                PairTradingStrategy.DEFAULT_ENTRY_Z_SCORE,
                PairTradingStrategy.DEFAULT_MIN_HALF_LIVES_IN_SAMPLE,
                PairTradingStrategy.DEFAULT_CONTROL_SHARE,
                new PairReliability(),
                new PairValidity());                    // minRemainingHalfLives

        CsvInstrumentDataBase csv = new CsvInstrumentDataBase(CSV_DIRECTORY);
        YahooFinanceLoader yahoo = new YahooFinanceLoader(csv, csv);
        // Cinq jours : assez pour prolonger un prix sur un week-end de Pâques.
        ImputationStrategy imputation = new LastObservationCarriedForwardStrategy(Duration.ofDays(5).toSeconds(), 0.0);

        Backtest<PairTradingCalibration> backtest = new Backtest<>(start, end, imputation, List.of(csv, yahoo),
                instruments, TIME_FRAME, CHART_DIRECTORY, MUTE_LOGS, OneDealPerCompany::new);
        StrategyBook<PairTradingCalibration> book = backtest.execute(strategy);
        MarketSummary.logSummary(instruments, backtest.getTradingContext());

        log.info("{} backtestCompleted closedPositions={} openPositions={}", LOG_TAG,
                book.getClosePositions().size(), book.getOpenPositions().size());
        DealPerformance.logSummary(book.getClosePositions(), AMOUNT_PER_DEAL);
        StrategyPerformance.logSummary(book, backtest.getFullContext(), start, AMOUNT_PER_DEAL, COST_RATE);
    }
}
