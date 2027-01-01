package org.fin.backtest;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.fin.candles.Candle;
import org.fin.chart.CandleChart;
import org.fin.context.DataContext;
import org.fin.context.DataContextException;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.loading.DataLoader;
import org.fin.loading.VectorDataLoader;
import org.fin.portfolio.OneDealPerCompany;
import org.fin.portfolio.WalletManager;
import org.fin.strategies.Candidate;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.fin.strategies.Strategy;
import org.fin.strategies.Validity;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.pairs.PairCandidate;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Backtest d'une stratégie factice sur des bougies synthétiques : elle propose TotalEnergies / BNP à chaque screen,
 * entre dès que possible et sort deux jours plus tard.
 */
@DisplayName("Backtest")
class BacktestTest {

    private static final long DAY = 86_400L;

    private final Logger logger = (Logger) LogManager.getLogger(Backtest.class);
    private final MessageCollector logs = new MessageCollector();
    private Level initialLevel;

    @BeforeEach
    void setUp() {
        initialLevel = logger.getLevel();
        logs.start();
        logger.addAppender(logs);
        logger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void tearDown() {
        logger.removeAppender(logs);
        logger.setLevel(initialLevel);
    }

    @Test
    @DisplayName("Entre dès le premier jour, sur la dernière bougie clôturée, et sort deux jours après")
    void shouldTradeFromFirstDay() throws DataContextException {
        // Du lundi 3 au vendredi 7 juin 2024 : aucune séance fériée.
        StrategyBook<PairTradingCalibration> book = backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, null).execute(new FakeStrategy());

        ClosePosition<PairTradingCalibration> deal = book.getClosePositions().getFirst();
        assertEquals(1, book.getClosePositions().size());
        assertEquals("FakeStrategy", deal.position().strategyId());
        assertEquals("FakeStrategy-1", deal.position().id());
        assertEquals(utc("2024-06-03"), deal.position().entryTime());
        assertEquals(utc("2024-05-31"), deal.position().legs().getFirst().entry().timestamp()); // vendredi
        assertEquals(utc("2024-06-05"), deal.exitTime());
        assertEquals(utc("2024-06-04"), deal.exits().get(Stock.TTE).timestamp());
    }

    /** La stratégie factice calibre β = 2 : 1 TotalEnergies contre 2 BNP. */
    @Test
    @DisplayName("Exécute chaque jambe avec la quantité donnée par son ratio")
    void shouldFillLegsWithQuantityRatios() throws DataContextException {
        StrategyBook<PairTradingCalibration> book = backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, null).execute(new FakeStrategy());

        List<FilledLeg> legs = book.getClosePositions().getFirst().position().legs();
        assertEquals(List.of(Stock.TTE, Stock.BNP), legs.stream().map(FilledLeg::instrument).toList());
        assertEquals(List.of(1.0, 2.0), legs.stream().map(FilledLeg::quantity).toList());
    }

    @Test
    @DisplayName("Un début le week-end ne donne aucune décision avant lui")
    void shouldNotDecideBeforeStart() throws DataContextException {
        FakeStrategy strategy = new FakeStrategy();

        backtest("2024-06-01", "2024-06-08", Stock.BNP, TimeFrame.D, null).execute(strategy);

        assertEquals(utc("2024-06-03"), strategy.screenTimes.getFirst());
    }

    @ParameterizedTest(name = "TotalEnergies et {0} en {1}")
    @CsvSource({"BNP, D", "AAPL, D", "BNP, HR", "AAPL, MI30", "BNP, MI5", "BNP, WK"})
    @DisplayName("Le premier screen dispose de 250 bougies communes, sans charger beaucoup plus")
    void shouldKnowEnoughCandlesAtFirstScreen(Stock other, TimeFrame timeFrame) throws DataContextException {
        FakeStrategy strategy = new FakeStrategy();

        backtest("2024-06-03", "2024-06-15", other, timeFrame, null).execute(strategy);

        int size = strategy.screenSizes.getFirst();
        assertTrue(size >= Backtest.MIN_DATA, "size=" + size);
        assertTrue(size <= 2 * Backtest.MIN_DATA, "size=" + size);
    }

    @Test
    @DisplayName("Le contexte de la période exclut l'historique chargé avant le début")
    void shouldExposeTradingPeriodOnly() throws DataContextException {
        TimeGrid grid = backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, null).getTradingContext().getTimeGrid(TimeFrame.D).grid();

        assertEquals(5, grid.size());
        assertEquals(utc("2024-06-03"), grid.getTimeStamp(0));
        assertEquals(utc("2024-06-07"), grid.getTimeStamp(4));
    }

    /** Le premier deal est exécuté sur la bougie du 31 mai, antérieure à start. */
    @ParameterizedTest(name = "TotalEnergies et {0} en {1}")
    @CsvSource({"BNP, D", "AAPL, D", "BNP, HR", "AAPL, MI30", "BNP, WK"})
    @DisplayName("Le contexte complet contient toutes les bougies nécessaires à la mesure de la performance")
    void shouldExposeEveryDealCandle(Stock other, TimeFrame timeFrame) throws DataContextException {
        Backtest<PairTradingCalibration> backtest = backtest("2024-06-03", "2024-06-29", other, timeFrame, null);
        StrategyBook<PairTradingCalibration> book = backtest.execute(new FakeStrategy());

        assertTrue(!book.getClosePositions().isEmpty());
        assertDoesNotThrow(() -> StrategyPerformance.logSummary(book, backtest.getFullContext(), utc("2024-06-03"), 1000, 0.001));
    }

    @Test
    @DisplayName("Le screen tourne une fois par semaine")
    void shouldScreenOnceAWeek() throws DataContextException {
        FakeStrategy strategy = new FakeStrategy();

        backtest("2024-06-03", "2024-06-29", Stock.BNP, TimeFrame.D, null).execute(strategy);

        assertEquals(List.of(utc("2024-06-03"), utc("2024-06-10"), utc("2024-06-17"), utc("2024-06-24")), strategy.screenTimes);
    }

    @Test
    @DisplayName("Avec un dossier, enregistre un graphique par deal clôturé")
    void shouldSaveOneChartPerDeal(@TempDir Path charts) throws DataContextException, IOException {
        StrategyBook<PairTradingCalibration> book = backtest("2024-06-03", "2024-06-29", Stock.BNP, TimeFrame.D, charts).execute(new FakeStrategy());

        try (Stream<Path> files = Files.walk(charts)) {
            assertEquals(book.getClosePositions().size(), files.filter(file -> file.toString().endsWith(".png")).count());
        }
        assertEquals(4, book.getClosePositions().size());
    }

    /**
     * Entrée sur la bougie du vendredi 31 mai, sortie sur celle du mardi 4 juin. Mêmes prix pour les deux jambes et
     * 1 TotalEnergies contre 2 BNP : gain du deal = 0,91 × 1/3 − 0,91 × 2/3 = −0,30 %.
     */
    @Test
    @DisplayName("Logge le gain du deal pondéré par les jambes et le motif de sortie, puis chaque jambe")
    void shouldLogClosedDealThenLegs() throws DataContextException {
        backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, null).execute(new FakeStrategy());

        assertEquals(List.of(
                "[BACKTEST] dealClosed entryDate=2024-05-31 id=FakeStrategy-1 legs=TTE.PA:LONG,BNP.PA:SHORT return=-0.30% reason=SELL_PRESSURE graph=none",
                "[BACKTEST] legClosed entryDate=2024-05-31 id=FakeStrategy-1 instrument=TTE.PA side=LONG entry=108.65 exit=109.64 return=+0.91% graph=none",
                "[BACKTEST] legClosed entryDate=2024-05-31 id=FakeStrategy-1 instrument=BNP.PA side=SHORT entry=108.65 exit=109.64 return=-0.91% graph=none"), logs.messages);
    }

    @Test
    @DisplayName("Au niveau info, une seule ligne par deal clôturé")
    void shouldLogSingleInfoLinePerDeal() throws DataContextException {
        logger.setLevel(Level.INFO);

        backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, null).execute(new FakeStrategy());

        assertEquals(1, logs.messages.size());
        assertTrue(logs.messages.getFirst().startsWith("[BACKTEST] dealClosed "));
    }

    /** Les logs coupés se vérifient sur le chargement, la stratégie et le backtest ; l'erreur d'après montre leur retour. */
    @Test
    @DisplayName("Avec muteLogs, aucun log pendant le chargement et l'exécution, puis les logs reviennent")
    void shouldMuteLogsUntilBacktestEnds() throws DataContextException {
        WaveDataLoader loader = new WaveDataLoader() {
            @Override
            public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) {
                logger.error("loading");
                return super.load(start, end, instrument, timeFrame);
            }
        };

        Backtest<PairTradingCalibration> backtest = new Backtest<>(utc("2024-06-03"), utc("2024-06-08"),
                new LastObservationCarriedForwardStrategy(1L, 0.0), List.of(loader), List.of(Stock.TTE, Stock.BNP), TimeFrame.D, null, true);
        logger.error("loaded");
        StrategyBook<PairTradingCalibration> book = backtest.execute(new FakeStrategy());
        logger.error("executed");

        assertEquals(1, book.getClosePositions().size());
        assertEquals(List.of("loaded", "executed"), logs.messages);
    }

    @Test
    @DisplayName("Avec muteLogs, une exception de la stratégie remonte et les logs reviennent")
    void shouldRestoreLogsAfterFailure() throws DataContextException {
        FakeStrategy strategy = new FakeStrategy() {
            @Override
            public List<Candidate<PairTradingCalibration>> screen(DataContext history) {
                throw new IllegalStateException("screen failure");
            }
        };
        Backtest<PairTradingCalibration> backtest = new Backtest<>(utc("2024-06-03"), utc("2024-06-08"),
                new LastObservationCarriedForwardStrategy(1L, 0.0), List.of(new WaveDataLoader()), List.of(Stock.TTE, Stock.BNP), TimeFrame.D, null, true);

        assertThrows(IllegalStateException.class, () -> backtest.execute(strategy));
        logger.error("after");

        assertEquals(List.of("after"), logs.messages);
    }

    @Test
    @DisplayName("Le graphique annoncé dans le log est le fichier enregistré")
    void shouldLogNameOfSavedChart(@TempDir Path charts) throws DataContextException, IOException {
        backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, charts).execute(new FakeStrategy());

        try (Stream<Path> files = Files.walk(charts)) {
            List<String> saved = files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(".png")).toList();
            assertEquals(List.of("FakeStrategy-1_2024-05-31_TotalEnergies_BNP-Paribas.png"), saved);
            assertEquals(3, logs.messages.size());
            assertTrue(logs.messages.stream().allMatch(message -> message.endsWith(" graph=" + saved.getFirst())));
        }
    }

    /** Le dossier demandé est un fichier existant : l'écriture échoue. */
    @Test
    @DisplayName("Un échec d'écriture des graphiques ne perd pas le résultat")
    void shouldKeepResultWhenChartsCannotBeSaved(@TempDir Path directory) throws DataContextException, IOException {
        Path file = Files.createFile(directory.resolve("file"));

        StrategyBook<PairTradingCalibration> book = backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, file).execute(new FakeStrategy());

        assertEquals(1, book.getClosePositions().size());
    }

    @Test
    @DisplayName("Une stratégie dont le graphique échoue ne perd pas le résultat")
    void shouldKeepResultWhenStrategyGraphFails(@TempDir Path charts) throws DataContextException {
        FakeStrategy strategy = new FakeStrategy() {
            @Override
            public CandleChart getGraph(ClosePosition<PairTradingCalibration> deal, DataContext context) {
                throw new IllegalStateException("graph failure");
            }
        };

        StrategyBook<PairTradingCalibration> book = backtest("2024-06-03", "2024-06-08", Stock.BNP, TimeFrame.D, charts).execute(strategy);

        assertEquals(1, book.getClosePositions().size());
    }

    /**
     * TotalEnergies / BNP et TotalEnergies / Apple sont proposées ensemble le 3 juin. La seconde, refusée, reste
     * candidate et entre le 5, à la bougie où la première sort.
     */
    @Test
    @DisplayName("Avec un deal par entreprise, la paire refusée entre dès que l'entreprise se libère")
    void shouldEnterRefusedPairOnceCompanyIsFree() throws DataContextException {
        StrategyBook<PairTradingCalibration> book = twoPairsBacktest(OneDealPerCompany::new).execute(new TwoPairsStrategy());

        List<OpenPosition<PairTradingCalibration>> deals = book.getClosePositions().stream().map(ClosePosition::position).toList();
        assertEquals(List.of(Stock.BNP, Stock.AAPL), deals.stream().map(deal -> deal.calibration().hedge()).toList());
        assertEquals(List.of(utc("2024-06-03"), utc("2024-06-05")), deals.stream().map(OpenPosition::entryTime).toList());
        assertEquals(List.of("TwoPairsStrategy-1", "TwoPairsStrategy-2"), deals.stream().map(OpenPosition::id).toList());
    }

    @Test
    @DisplayName("Sans wallet, les deux paires entrent ensemble")
    void shouldNotLimitDealsByDefault() throws DataContextException {
        StrategyBook<PairTradingCalibration> book = twoPairsBacktest(WalletManager::unlimited).execute(new TwoPairsStrategy());

        assertEquals(List.of(utc("2024-06-03"), utc("2024-06-03")),
                book.getClosePositions().stream().map(deal -> deal.position().entryTime()).toList());
    }

    /** Fin le 4 juin : le premier deal est encore ouvert et occuperait TotalEnergies si le wallet était partagé. */
    @Test
    @DisplayName("Chaque exécution part d'un wallet neuf")
    void shouldUseNewWalletForEachExecution() throws DataContextException {
        Backtest<PairTradingCalibration> backtest = twoPairsBacktest("2024-06-04", OneDealPerCompany::new);

        int first = backtest.execute(new TwoPairsStrategy()).getOpenPositions().size();
        int second = backtest.execute(new TwoPairsStrategy()).getOpenPositions().size();

        assertEquals(1, first);
        assertEquals(1, second);
    }

    @ParameterizedTest(name = "mise = {0}")
    @ValueSource(doubles = {0.5, -1, 2, Double.NaN})
    @DisplayName("Refuse une mise autre que 0 ou 1, qui serait ignorée par la mesure de performance")
    void shouldRejectPartialAllocation(double allocation) throws DataContextException {
        Backtest<PairTradingCalibration> backtest = twoPairsBacktest(() -> new WalletManager() {
            @Override
            public double allocate(OpenPosition<?> position) {
                return allocation;
            }

            @Override
            public void onClose(ClosePosition<?> closed) {
            }
        });

        assertThrows(IllegalStateException.class, () -> backtest.execute(new TwoPairsStrategy()));
    }

    private static Backtest<PairTradingCalibration> twoPairsBacktest(Supplier<WalletManager> walletFactory) throws DataContextException {
        return twoPairsBacktest("2024-06-08", walletFactory);
    }

    private static Backtest<PairTradingCalibration> twoPairsBacktest(String end, Supplier<WalletManager> walletFactory) throws DataContextException {
        return new Backtest<>(utc("2024-06-03"), utc(end), new LastObservationCarriedForwardStrategy(1L, 0.0),
                List.of(new WaveDataLoader()), List.of(Stock.TTE, Stock.BNP, Stock.AAPL), TimeFrame.D, null, false, walletFactory);
    }

    private static Backtest<PairTradingCalibration> backtest(String start, String end, Instrument other, TimeFrame timeFrame, Path charts) throws DataContextException {
        return new Backtest<>(utc(start), utc(end), new LastObservationCarriedForwardStrategy(1L, 0.0),
                List.of(new WaveDataLoader()), List.of(Stock.TTE, other), timeFrame, charts);
    }

    private static long utc(String day) {
        return TimeTools.fromDateTimeStringToLong(day + "T00:00:00", ZoneIdEnum.UTC);
    }

    /** Retient les messages loggés par Backtest. */
    private static final class MessageCollector extends AbstractAppender {

        private final List<String> messages = new ArrayList<>();

        private MessageCollector() {
            super("messageCollector", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }
    }

    /** Une bougie par date valide demandée, au prix oscillant autour de 100. */
    private static class WaveDataLoader implements DataLoader {

        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) {
            return VectorDataLoader.validDates(instrument, timeFrame, start, end).stream()
                    .map(date -> {
                        double price = 100 + 10 * Math.sin(date / (20.0 * DAY));
                        return Candle.ofPrice(instrument, date, price, price + 1, price - 1, price + 0.5, 1000);
                    })
                    .toList();
        }

        @Override
        public String getLabel() {
            return "wave";
        }

        @Override
        public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> candles) {
        }
    }

    private static class FakeStrategy implements Strategy<PairTradingCalibration> {

        private final List<Long> screenTimes = new ArrayList<>();
        private final List<Integer> screenSizes = new ArrayList<>();

        @Override
        public List<Candidate<PairTradingCalibration>> screen(DataContext history) {
            screenTimes.add(history.getCurrentTimestamp());
            screenSizes.add(history.getSize(history.getTimeFrames()[0]));
            long now = history.getCurrentTimestamp();
            Instrument other = history.getInstruments().stream().filter(instrument -> instrument != Stock.TTE).findFirst().orElseThrow();
            return List.of(new PairCandidate(new PairTradingCalibration(Stock.TTE, other, history.getTimeFrames()[0], 0.0, 2.0, 1.0, 5.0, now, 0.8), now));
        }

        @Override
        public Validity validity(PairTradingCalibration calibration, DataContext history) {
            return Validity.VALID;
        }

        @Override
        public Side side(PairTradingCalibration calibration, DataContext history) {
            return Side.LONG;
        }

        @Override
        public double strength(PairTradingCalibration calibration, DataContext history) {
            return 1.0;
        }

        @Override
        public double sellPressure(OpenPosition<PairTradingCalibration> position, DataContext history) {
            return history.getCurrentTimestamp() >= position.entryTime() + 2 * DAY ? 1.0 : 0.0;
        }
    }

    /** Propose TotalEnergies contre BNP, puis contre Apple. */
    private static final class TwoPairsStrategy extends FakeStrategy {

        @Override
        public List<Candidate<PairTradingCalibration>> screen(DataContext history) {
            long now = history.getCurrentTimestamp();
            return Stream.of(Stock.BNP, Stock.AAPL)
                    .<Candidate<PairTradingCalibration>>map(hedge -> new PairCandidate(
                            new PairTradingCalibration(Stock.TTE, hedge, TimeFrame.D, 0.0, 2.0, 1.0, 5.0, now, 0.8), now))
                    .toList();
        }
    }
}
