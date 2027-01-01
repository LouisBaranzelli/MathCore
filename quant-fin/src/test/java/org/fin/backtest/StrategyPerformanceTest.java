package org.fin.backtest;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.fin.candles.Candle;
import org.fin.context.DataContext;
import org.fin.context.SyntheticContexts;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.ExitReason;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.math.vector.ArrayVector;
import org.series.timeserie.TimeFrame;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link StrategyPerformance} sur les messages loggés. Séances des 19, 20, 23, 24 et 27 décembre 2024, mesure à
 * partir du 20 : la clôture du 19 est le premier prix et il y a quatre gains.
 */
@DisplayName("Performance de la stratégie dans le temps")
class StrategyPerformanceTest {

    private static final double[] TTE = {100, 110, 105, 105, 115};
    private static final double[] BNP = {50, 50, 50, 45, 50};
    private static final long START = day(20);

    private final Logger logger = (Logger) LogManager.getLogger(StrategyPerformance.class);
    private final MessageCollector collector = new MessageCollector();
    private final StrategyBook<PairTradingCalibration> book = new StrategyBook<>();
    private Level initialLevel;

    @BeforeEach
    void setUp() {
        initialLevel = logger.getLevel();
        collector.start();
        logger.addAppender(collector);
        logger.setLevel(Level.INFO);
    }

    @AfterEach
    void tearDown() {
        logger.removeAppender(collector);
        logger.setLevel(initialLevel);
    }

    /**
     * 10 TotalEnergies du 19 au 23 : +100, −50. 20 BNP depuis le 20, encore ouvertes : 0, −100, +100.
     * Total : +100, −50, −100, +100. Moyenne 12,5, variance 10 625, 4 gains en 8 jours soit 182,625 par an :
     * Sharpe 0,12127 × 13,514 ≈ 1,639. Cumul 100, 50, −50, 50 : perte maximale 150. Deals ouverts : 1, 2, 1, 1,
     * donc un capital de 2 × 1 000 : croissance 50 / 2 000 et perte maximale 150 / 2 000. Plus haut du cumul : 100.
     * Erreur standard du Sharpe : √(365,25 / 8 + 1,639² / 8) = 6,782. Une tranche par gain : écart-type 103,08,
     * t = 12,5 / (103,08 / √4) = 0,24.
     * Rendements du marché : +5, −2,27, −5, +10,32 %, de corrélation 0,950 avec les gains.
     */
    @Test
    @DisplayName("Additionne chaque jour les deals clôturés et encore ouverts")
    void shouldSumDealsPerCandle() {
        close(open(Stock.TTE, Stock.BNP, 0, Side.LONG, 19, 100, 50), 23, 105, 50);
        open(Stock.BNP, Stock.AAPL, 0, Side.LONG, 20, 50, 0);

        StrategyPerformance.logSummary(book, context(), START, 1000, 0);

        assertEquals(List.of("""
                [STRATEGY PERFORMANCE] strategySummary
                  period     timeFrame=D firstCandle=2024-12-20T00:00:00Z lastCandle=2024-12-27T00:00:00Z
                  deals      closedDeals=1 openDeals=1 meanOpenDeals=1.3 maxOpenDeals=2 amountPerDeal=1000.00
                  backtest   maxBudget=2000.00 totalGain=+50.00 totalGainPct=+2.50% totalCosts=0.00 costRatePct=0.000%
                  drawdown   maxDrawdown=150.00 budgetPct=7.50% gainPct=300.0% peak=100.00
                  sharpe     sharpeAnnualized=1.639 low=-5.143 high=8.421 confidencePct=68% marketCorrelation=0.950
                  stability  verdict=UNSTABLE tStat=0.24 meanGain=+12.50 stdGain=103.08 positiveSlices=2/4
                  gains      from 2024-12-20 2024-12-23 2024-12-24 2024-12-27
                             gain    +100.00     -50.00    -100.00    +100.00"""), collector.messages);
    }

    /**
     * 10 TotalEnergies achetées le 10, encore ouvertes : 11 gains du 11 au 27, donc 9 tranches d'une bougie et une
     * dernière de deux (−20 le 24, +30 le 27).
     */
    @Test
    @DisplayName("Découpe la période en 10 tranches dont la somme est le gain total")
    void shouldSplitGainsIntoTenSlices() {
        double[] tte = {100, 101, 103, 102, 102, 100, 105, 104, 104, 110, 108, 111};
        double[] bnp = {50, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50, 50};
        DataContext context = SyntheticContexts.of(Map.of(Stock.TTE, new ArrayVector(tte), Stock.BNP, new ArrayVector(bnp)));
        open(Stock.TTE, Stock.BNP, 0, Side.LONG, 10, 100, 50);

        StrategyPerformance.logSummary(book, context, day(11), 1000, 0);

        assertTrue(summary().contains("totalGain=+110.00 "), summary());
        assertTrue(summary().endsWith("""
                  gains      from 2024-12-11 2024-12-12 2024-12-13 2024-12-16 2024-12-17 2024-12-18 2024-12-19 2024-12-20 2024-12-23 2024-12-24
                             gain     +10.00     +20.00     -10.00      +0.00     -20.00     +50.00     -10.00      +0.00     +60.00     +10.00""".indent(2).stripTrailing()), summary());
    }

    @Test
    @DisplayName("Sans bénéfice, la perte maximale n'a pas de part du gain")
    void shouldNotDivideDrawdownByLoss() {
        close(open(Stock.TTE, Stock.BNP, 0, Side.SHORT, 19, 100, 50), 23, 105, 50);

        StrategyPerformance.logSummary(book, context(), START, 1000, 0);

        assertTrue(summary().contains("totalGain=-50.00 "), summary());
        assertTrue(summary().contains("maxDrawdown=100.00 budgetPct=10.00% gainPct=n/a "), summary());
    }

    /**
     * 10 TotalEnergies achetées à 100, quatre gains d'une tranche chacun. Gains 10, 10, 10, −10 : moyenne 5,
     * écart-type 10, t = 1. Gains 10, 20, 10, 20 : t = 15 / (5,774 / 2) = 5,20. Gains −10, −20, −10, −20 : l'opposé.
     */
    @ParameterizedTest(name = "clôtures {0}, {1}, {2}, {3} : {4}")
    @CsvSource({
            "101, 102, 103, 102, UNCERTAIN tStat=1.00",
            "101, 103, 104, 106, STABLE tStat=5.20",
            "99, 97, 96, 94, UNSTABLE tStat=-5.20"})
    @DisplayName("Conclut sur la stabilité d'après le t des tranches")
    void shouldGiveStabilityVerdict(double first, double second, double third, double fourth, String expected) {
        DataContext context = SyntheticContexts.of(Map.of(Stock.TTE, new ArrayVector(new double[]{100, first, second, third, fourth}),
                Stock.BNP, new ArrayVector(BNP)));
        open(Stock.TTE, Stock.BNP, 0, Side.LONG, 19, 100, 50);

        StrategyPerformance.logSummary(book, context, START, 1000, 0);

        assertTrue(summary().contains("verdict=" + expected + " "), summary());
    }

    /** Entrées de 1 000 et 1 000, sortie de 1 050 : frais 1 + 1 + 1,05. Le deal ouvert ne paie pas de sortie. */
    @Test
    @DisplayName("Déduit les frais de chaque ordre exécuté")
    void shouldDeductCosts() {
        close(open(Stock.TTE, Stock.BNP, 0, Side.LONG, 19, 100, 50), 23, 105, 50);
        open(Stock.BNP, Stock.AAPL, 0, Side.LONG, 20, 50, 0);

        StrategyPerformance.logSummary(book, context(), START, 1000, 0.001);

        assertTrue(summary().contains("totalGain=+46.95 totalGainPct=+2.35% totalCosts=3.05 costRatePct=0.100%"), summary());
    }

    /**
     * Valeurs d'entrée 1 × 100 et 4 × 50 : 333,33 sur TotalEnergies, 666,67 sur BNP, soit 3,333 et 13,333 actions.
     * LONG : 3,333 × 5 − 13,333 × (−5) = +83,33 au 24 décembre.
     */
    @ParameterizedTest(name = "beta={0} {1} : {2}")
    @CsvSource({"4, LONG, +83.33", "4, SHORT, -83.33", "-4, LONG, -50.00"})
    @DisplayName("Répartit le montant entre les jambes selon beta et le prix d'entrée")
    void shouldSplitAmountByBeta(double beta, Side direction, String expectedGain) {
        close(open(Stock.TTE, Stock.BNP, beta, direction, 19, 100, 50), 24, 105, 45);

        StrategyPerformance.logSummary(book, context(), START, 1000, 0);

        assertTrue(summary().contains("totalGain=" + expectedGain + " "), summary());
    }

    @ParameterizedTest(name = "beta={0} {1}")
    @CsvSource({"4, LONG", "4, SHORT", "-4, LONG", "0, LONG"})
    @DisplayName("Sans frais, le gain d'un deal est son dealReturn appliqué au montant investi")
    void shouldMatchDealReturn(double beta, Side direction) {
        close(open(Stock.TTE, Stock.BNP, beta, direction, 19, 100, 50), 24, 105, 45);

        StrategyPerformance.logSummary(book, context(), START, 1000, 0);

        String expected = String.format(Locale.ROOT, "totalGain=%+.2f ", 1000 * book.getClosePositions().getFirst().dealReturn());
        assertTrue(summary().contains(expected), summary());
    }

    @Test
    @DisplayName("Refuse un deal dont les jambes ne sont pas entrées sur la même bougie")
    void shouldRejectLegsOnDifferentCandles() {
        PairTradingCalibration calibration = new PairTradingCalibration(Stock.TTE, Stock.BNP, TimeFrame.D, 0.0, 1.0, 1.0, 5.0, 0L, 0.8);
        List<FilledLeg> legs = List.of(new FilledLeg(Stock.TTE, Side.LONG, 1.0, flat(Stock.TTE, 19, 100)),
                new FilledLeg(Stock.BNP, Side.SHORT, 1.0, flat(Stock.BNP, 20, 50)));
        book.open(new OpenPosition<>("p", "s", Side.LONG, legs, day(20), calibration));

        assertThrows(IllegalArgumentException.class, () -> StrategyPerformance.logSummary(book, context(), START, 1000, 0));
    }

    /** Même cas que {@link #shouldSumDealsPerCandle} : moyenne 12,5, écart-type √10 625, 182,625 gains par an. */
    @Test
    @DisplayName("Renvoie le Sharpe annualisé du résumé")
    void shouldReturnSharpe() {
        close(open(Stock.TTE, Stock.BNP, 0, Side.LONG, 19, 100, 50), 23, 105, 50);
        open(Stock.BNP, Stock.AAPL, 0, Side.LONG, 20, 50, 0);

        double sharpe = StrategyPerformance.sharpe(book, context(), START, 1000, 0);

        assertEquals(12.5 / Math.sqrt(10_625) * Math.sqrt(182.625), sharpe, 1e-9);
        assertTrue(collector.messages.isEmpty());
    }

    @Test
    @DisplayName("Sans deal, le Sharpe renvoyé est NaN")
    void shouldReturnNaNWithoutDeal() {
        assertTrue(Double.isNaN(StrategyPerformance.sharpe(book, context(), START, 1000, 0)));
    }

    @Test
    @DisplayName("Sans deal, le gain est nul et le Sharpe n'est pas défini")
    void shouldLogEmptyBook() {
        StrategyPerformance.logSummary(book, context(), START, 1000, 0.001);

        assertTrue(summary().contains("meanOpenDeals=0.0 maxOpenDeals=0"), summary());
        assertTrue(summary().contains("maxBudget=0.00 totalGain=+0.00 totalGainPct=NaN totalCosts=0.00"), summary());
        assertTrue(summary().contains("maxDrawdown=0.00 budgetPct=NaN gainPct=n/a peak=0.00"), summary());
        assertTrue(summary().contains("sharpeAnnualized=NaN low=NaN high=NaN confidencePct=68% marketCorrelation=NaN"), summary());
        assertTrue(summary().contains("verdict=n/a tStat=NaN meanGain=+0.00 stdGain=0.00 positiveSlices=0/4"), summary());
    }

    /** Le 21 est un samedi, le 18 précède le contexte, le 19 précède une mesure commencée le 23. */
    @ParameterizedTest(name = "entrée le {0}, mesure à partir du {1}")
    @CsvSource({"21, 20", "18, 20", "19, 23"})
    @DisplayName("Refuse un deal dont la bougie d'entrée manque dans la période")
    void shouldRejectMissingEntryCandle(int entryDay, int startDay) {
        open(Stock.TTE, Stock.BNP, 0, Side.LONG, entryDay, 100, 50);

        assertThrows(IllegalArgumentException.class, () -> StrategyPerformance.logSummary(book, context(), day(startDay), 1000, 0));
    }

    @Test
    @DisplayName("Refuse un deal dont la bougie de sortie manque dans le contexte")
    void shouldRejectMissingExitCandle() {
        close(open(Stock.TTE, Stock.BNP, 0, Side.LONG, 19, 100, 50), 22, 105, 50);

        assertThrows(IllegalArgumentException.class, () -> StrategyPerformance.logSummary(book, context(), START, 1000, 0));
    }

    @ParameterizedTest(name = "montant={0} frais={1}")
    @CsvSource({"0, 0", "-1, 0", "NaN, 0", "Infinity, 0", "1000, -0.001", "1000, NaN", "1000, Infinity"})
    @DisplayName("Refuse un montant ou des frais invalides")
    void shouldRejectInvalidAmounts(double amount, double costRate) {
        assertThrows(IllegalArgumentException.class, () -> StrategyPerformance.logSummary(book, context(), START, amount, costRate));
    }

    @Test
    @DisplayName("Avec un seul gain, avertit sans rien calculer")
    void shouldWarnWhenTooShort() {
        StrategyPerformance.logSummary(book, context(), day(27), 1000, 0);

        assertEquals(List.of("[STRATEGY PERFORMANCE] notEnoughCandles timeFrame=D gains=1 required=2"), collector.messages);
    }

    private String summary() {
        return collector.messages.getFirst();
    }

    /** Ouvre dans le carnet, le {@code day} décembre ; beta nul : la seule jambe est {@code dependent}. */
    private OpenPosition<PairTradingCalibration> open(Instrument dependent, Instrument hedge, double beta, Side direction, int day,
                                                      double dependentPrice, double hedgePrice) {
        PairTradingCalibration calibration = new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, beta, 1.0, 5.0, 0L, 0.8);
        Map<Instrument, Double> prices = Map.of(dependent, dependentPrice, hedge, hedgePrice);
        List<FilledLeg> legs = calibration.legs(direction).stream()
                .map(leg -> new FilledLeg(leg.instrument(), leg.side(), leg.quantityRatio(), flat(leg.instrument(), day, prices.get(leg.instrument()))))
                .toList();
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", direction, legs, day(day), calibration);
        book.open(position);
        return position;
    }

    private void close(OpenPosition<PairTradingCalibration> position, int day, double dependentPrice, double hedgePrice) {
        Map<Instrument, Double> prices = Map.of(position.calibration().dependent(), dependentPrice, position.calibration().hedge(), hedgePrice);
        Map<Instrument, Candle> exits = position.legs().stream().map(FilledLeg::instrument)
                .collect(Collectors.toMap(instrument -> instrument, instrument -> flat(instrument, day, prices.get(instrument))));
        book.close(new ClosePosition<>(position, exits, day(day), ExitReason.SELL_PRESSURE));
    }

    private static DataContext context() {
        return SyntheticContexts.of(Map.of(Stock.TTE, new ArrayVector(TTE), Stock.BNP, new ArrayVector(BNP)));
    }

    private static long day(int dayOfDecember) {
        return Instant.parse("2024-12-" + dayOfDecember + "T00:00:00Z").getEpochSecond();
    }

    private static Candle flat(Instrument instrument, int day, double price) {
        return Candle.ofPrice(instrument, day(day), price, price, price, price, 0);
    }

    /** Garde en mémoire les messages loggés. */
    private static final class MessageCollector extends AbstractAppender {

        private final List<String> messages = new ArrayList<>();

        private MessageCollector() {
            super("collector", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }
    }
}
