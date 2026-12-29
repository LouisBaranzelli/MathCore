package org.fin.backtest;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.fin.candles.Candle;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.ExitReason;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.timeserie.TimeFrame;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link DealPerformance} sur les messages loggés, avec des deals à une jambe entrés à 100. */
@DisplayName("Résumé de performance des deals")
class DealPerformanceTest {

    private final Logger logger = (Logger) LogManager.getLogger(DealPerformance.class);
    private final MessageCollector collector = new MessageCollector();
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

    /** Gains de +1, +2 et +6 % : moyenne 3, variance (4 + 1 + 9) / 2 = 7, Sharpe 3 / √7 ≈ 1,134. */
    @Test
    @DisplayName("Logge le nombre de deals, le gain moyen, la variance et le Sharpe")
    void shouldLogSummary() {
        DealPerformance.logSummary(List.of(deal(101), deal(102), deal(106)));

        assertEquals("[DEAL PERFORMANCE] dealSummary deals=3 timeFrame=D meanHoldingPeriods=2.0 meanReturnPct=+3.00 variancePct2=7.0000 sharpePerDeal=1.134",
                collector.messages.getFirst());
    }

    @Test
    @DisplayName("Un gain moyen négatif donne un Sharpe négatif")
    void shouldLogNegativeSharpe() {
        DealPerformance.logSummary(List.of(deal(99), deal(97)));

        assertEquals("[DEAL PERFORMANCE] dealSummary deals=2 timeFrame=D meanHoldingPeriods=2.0 meanReturnPct=-2.00 variancePct2=2.0000 sharpePerDeal=-1.414",
                collector.messages.getFirst());
    }

    @Test
    @DisplayName("Sans deal, logge seulement un nombre nul")
    void shouldLogEmptyList() {
        DealPerformance.logSummary(List.of());

        assertEquals(List.of("[DEAL PERFORMANCE] dealSummary deals=0"), collector.messages);
    }

    @Test
    @DisplayName("Un seul deal n'a ni variance ni Sharpe")
    void shouldLogSingleDeal() {
        DealPerformance.logSummary(List.of(deal(102)));

        assertEquals("[DEAL PERFORMANCE] dealSummary deals=1 timeFrame=D meanHoldingPeriods=2.0 meanReturnPct=+2.00", collector.messages.getFirst());
    }

    @Test
    @DisplayName("Des gains tous égaux donnent un Sharpe non défini")
    void shouldLogUndefinedSharpe() {
        DealPerformance.logSummary(List.of(deal(150), deal(150)));

        assertEquals("[DEAL PERFORMANCE] dealSummary deals=2 timeFrame=D meanHoldingPeriods=2.0 meanReturnPct=+50.00 variancePct2=0.0000 sharpePerDeal=NaN",
                collector.messages.getFirst());
    }

    @Test
    @DisplayName("Logge le nombre et la part de chaque motif de sortie")
    void shouldLogExitReasonShares() {
        DealPerformance.logSummary(List.of(deal(101, ExitReason.BREAKDOWN), deal(102, ExitReason.BREAKDOWN), deal(103, ExitReason.DRIFT), deal(104, ExitReason.SELL_PRESSURE)));

        assertEquals(List.of("[DEAL PERFORMANCE] exitReason reason=BREAKDOWN deals=2 sharePct=50.0",
                "[DEAL PERFORMANCE] exitReason reason=DRIFT deals=1 sharePct=25.0",
                "[DEAL PERFORMANCE] exitReason reason=EXPIRED deals=0 sharePct=0.0",
                "[DEAL PERFORMANCE] exitReason reason=SELL_PRESSURE deals=1 sharePct=25.0"), collector.messages.subList(1, collector.messages.size()));
    }

    @Test
    @DisplayName("Un motif de sortie jamais rencontré est loggé à 0 %")
    void shouldLogMissingExitReason() {
        DealPerformance.logSummary(List.of(deal(101, ExitReason.BREAKDOWN)));

        assertEquals("[DEAL PERFORMANCE] exitReason reason=SELL_PRESSURE deals=0 sharePct=0.0", collector.messages.getLast());
    }

    @Test
    @DisplayName("Refuse une liste nulle")
    void shouldRejectNull() {
        assertThrows(NullPointerException.class, () -> DealPerformance.logSummary(null));
    }

    /** Une et deux séances : moyenne 1,5. */
    @Test
    @DisplayName("Logge la durée moyenne des deals")
    void shouldLogMeanHoldingPeriods() {
        DealPerformance.logSummary(List.of(deal(TimeFrame.D, "2024-06-03T00:00", "2024-06-04T00:00"), deal(TimeFrame.D, "2024-06-03T00:00", "2024-06-05T00:00")));

        assertTrue(collector.messages.getFirst().contains("timeFrame=D meanHoldingPeriods=1.5 "), collector.messages.getFirst());
    }

    /** Dates des bougies de TotalEnergies, en UTC : Paris est à UTC+2 en été, la bourse y cote de 9 h à 17 h 30. */
    @ParameterizedTest(name = "{0} de {1} à {2} : {3}")
    @CsvSource({
            "D, 2024-06-03T00:00, 2024-06-03T00:00, 0",       // même bougie
            "D, 2024-05-31T00:00, 2024-06-04T00:00, 2",       // vendredi à mardi : sans le week-end
            "D, 2024-12-24T00:00, 2024-12-27T00:00, 1",       // sans les 25 et 26 décembre
            "WK, 2024-05-31T00:00, 2024-06-14T00:00, 2",
            "HR, 2024-06-03T08:00, 2024-06-03T11:00, 3",
            "HR, 2024-05-31T14:00, 2024-06-03T07:00, 2",      // vendredi 16 h à lundi 9 h : bougies de 17 h et 9 h
            "MI30, 2024-06-03T15:00, 2024-06-04T07:00, 1"})   // dernière bougie du lundi à la première du mardi
    @DisplayName("La durée ne compte que les périodes cotées du time frame")
    void shouldCountQuotedPeriodsOnly(TimeFrame timeFrame, String entry, String exit, String expected) {
        DealPerformance.logSummary(List.of(deal(timeFrame, entry, exit)));

        String message = "[DEAL PERFORMANCE] dealSummary deals=1 timeFrame=" + timeFrame + " meanHoldingPeriods=" + expected + ".0 meanReturnPct=+2.00";
        assertEquals(message, collector.messages.getFirst());
    }

    /** Le 4 juillet est férié à New York, pas à Paris. */
    @Test
    @DisplayName("Une séance fermée pour une seule des jambes ne compte pas")
    void shouldSkipPeriodsMissingOnOneLeg() {
        DealPerformance.logSummary(List.of(pairDeal("2024-07-03T00:00", "2024-07-05T00:00")));

        assertTrue(collector.messages.getFirst().contains("meanHoldingPeriods=1.0 "), collector.messages.getFirst());
    }

    /** Achat à 100 revendu à {@code exitPrice}, tenu deux séances. */
    private static ClosePosition<PairTradingCalibration> deal(double exitPrice) {
        return deal(exitPrice, ExitReason.SELL_PRESSURE);
    }

    private static ClosePosition<PairTradingCalibration> deal(double exitPrice, ExitReason reason) {
        return deal(exitPrice, reason, TimeFrame.D, utc("2024-06-03T00:00"), utc("2024-06-05T00:00"));
    }

    private static ClosePosition<PairTradingCalibration> deal(TimeFrame timeFrame, String entry, String exit) {
        return deal(102, ExitReason.SELL_PRESSURE, timeFrame, utc(entry), utc(exit));
    }

    /** {@code entry} et {@code exit} datent les bougies ; beta nul, donc une seule jambe. */
    private static ClosePosition<PairTradingCalibration> deal(double exitPrice, ExitReason reason, TimeFrame timeFrame, long entry, long exit) {
        PairTradingCalibration calibration = new PairTradingCalibration(Stock.TTE, Stock.AAPL, timeFrame, 0.0, 0.0, 1.0, 5.0, 0L, 0.8);
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", Side.LONG,
                List.of(new FilledLeg(Stock.TTE, Side.LONG, 1.0, flat(Stock.TTE, entry, 100))), entry, calibration);
        return new ClosePosition<>(position, Map.of(Stock.TTE, flat(Stock.TTE, exit, exitPrice)), exit, reason);
    }

    /** TotalEnergies acheté contre Apple vendu, à prix constants. */
    private static ClosePosition<PairTradingCalibration> pairDeal(String entry, String exit) {
        PairTradingCalibration calibration = new PairTradingCalibration(Stock.TTE, Stock.AAPL, TimeFrame.D, 0.0, 1.0, 1.0, 5.0, 0L, 0.8);
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", Side.LONG,
                List.of(new FilledLeg(Stock.TTE, Side.LONG, 1.0, flat(Stock.TTE, utc(entry), 100)),
                        new FilledLeg(Stock.AAPL, Side.SHORT, 1.0, flat(Stock.AAPL, utc(entry), 100))), utc(entry), calibration);
        return new ClosePosition<>(position, Map.of(Stock.TTE, flat(Stock.TTE, utc(exit), 100), Stock.AAPL, flat(Stock.AAPL, utc(exit), 100)),
                utc(exit), ExitReason.SELL_PRESSURE);
    }

    private static long utc(String dateTime) {
        return LocalDateTime.parse(dateTime).toEpochSecond(ZoneOffset.UTC);
    }

    private static Candle flat(Instrument instrument, long timestamp, double price) {
        return Candle.ofPrice(instrument, timestamp, price, price, price, price, 0);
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
