package org.fin.indicators;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.fin.context.DataContext;
import org.fin.context.SliceDataContext;
import org.fin.context.SyntheticContexts;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.math.vector.ArrayVector;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests de {@link MarketSummary} sur les messages loggés, avec des clôtures journalières choisies à la main. */
@DisplayName("Résumé du marché sur une période")
class MarketSummaryTest {

    private final Logger logger = (Logger) LogManager.getLogger(MarketSummary.class);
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

    /**
     * Séances des 20, 23, 24 et 27 décembre 2024 : 3 rendements en 7 jours, soit 3 × 365,25 / 7 ≈ 156,5 par an.
     * TotalEnergies : +10, −10, +10 % : moyenne 10/3, variance 400/3, Sharpe 0,2887 × √156,5 ≈ 3,612. BNP est constante.
     * Marché : +5, −5, +5 %, soit 1,05 × 0,95 × 1,05 = 1,047375 et une variance quatre fois plus faible.
     */
    @Test
    @DisplayName("Logge une ligne par instrument, puis le marché équipondré")
    void shouldLogInstrumentsThenMarket() {
        DataContext context = context(new double[]{100, 110, 99, 108.9}, new double[]{50, 50, 50, 50});

        MarketSummary.logSummary(List.of(Stock.TTE, Stock.BNP), context);

        assertEquals(List.of(
                "[MARKET SUMMARY] instrumentSummary ticker=" + Stock.TTE.getTicker() + " timeFrame=D growthPct=+8.90 variancePct2=133.3333 sharpeAnnualized=3.612",
                "[MARKET SUMMARY] instrumentSummary ticker=" + Stock.BNP.getTicker() + " timeFrame=D growthPct=+0.00 variancePct2=0.0000 sharpeAnnualized=NaN",
                "[MARKET SUMMARY] marketSummary instruments=2 timeFrame=D firstCandle=2024-12-20T00:00:00Z lastCandle=2024-12-27T00:00:00Z candles=4 growthPct=+4.74 variancePct2=33.3333 sharpeAnnualized=3.612"),
                collector.messages);
    }

    /** Rendements opposés : chaque action varie, leur moyenne non. */
    @Test
    @DisplayName("Des instruments opposés donnent un marché de variance nulle")
    void shouldCancelOppositeReturns() {
        DataContext context = context(new double[]{100, 150, 75}, new double[]{100, 50, 75});

        MarketSummary.logSummary(List.of(Stock.TTE, Stock.BNP), context);

        assertEquals("[MARKET SUMMARY] marketSummary instruments=2 timeFrame=D firstCandle=2024-12-23T00:00:00Z lastCandle=2024-12-27T00:00:00Z candles=3 growthPct=+0.00 variancePct2=0.0000 sharpeAnnualized=NaN",
                collector.messages.getLast());
    }

    /** Le saut de 1 à 100 précède la tranche : les rendements lus sont +10, −10 et +10 %. */
    @Test
    @DisplayName("Ignore les bougies antérieures à la période du contexte")
    void shouldIgnoreCandlesBeforePeriod() {
        DataContext full = context(new double[]{1, 100, 110, 99, 108.9}, new double[]{50, 50, 50, 50, 50});
        long start = Instant.parse("2024-12-20T00:00:00Z").getEpochSecond();

        MarketSummary.logSummary(List.of(Stock.TTE), new SliceDataContext(start, SyntheticContexts.END, full));

        assertEquals("[MARKET SUMMARY] instrumentSummary ticker=" + Stock.TTE.getTicker() + " timeFrame=D growthPct=+8.90 variancePct2=133.3333 sharpeAnnualized=3.612",
                collector.messages.getFirst());
    }

    @Test
    @DisplayName("Un marché en baisse donne une croissance et un Sharpe négatifs")
    void shouldLogNegativeSharpe() {
        // −10, +10, −10 % : opposé du premier test.
        DataContext context = context(new double[]{100, 90, 99, 89.1}, new double[]{50, 50, 50, 50});

        MarketSummary.logSummary(List.of(Stock.TTE), context);

        assertEquals("[MARKET SUMMARY] instrumentSummary ticker=" + Stock.TTE.getTicker() + " timeFrame=D growthPct=-10.90 variancePct2=133.3333 sharpeAnnualized=-3.612",
                collector.messages.getFirst());
    }

    @Test
    @DisplayName("Avec deux bougies, avertit sans calculer de variance")
    void shouldWarnWhenTooShort() {
        MarketSummary.logSummary(List.of(Stock.TTE), context(new double[]{100, 110}, new double[]{50, 50}));

        assertEquals(List.of("[MARKET SUMMARY] notEnoughCandles timeFrame=D candles=2 required=3"), collector.messages);
    }

    @Test
    @DisplayName("Refuse une liste vide ou nulle, un contexte nul et un instrument absent du contexte")
    void shouldRejectInvalidArguments() {
        DataContext context = context(new double[]{100, 110, 99}, new double[]{50, 50, 50});

        assertThrows(IllegalArgumentException.class, () -> MarketSummary.logSummary(List.of(), context));
        assertThrows(NullPointerException.class, () -> MarketSummary.logSummary(null, context));
        assertThrows(NullPointerException.class, () -> MarketSummary.logSummary(List.of(Stock.TTE), null));
        assertThrows(IllegalArgumentException.class, () -> MarketSummary.logSummary(List.of(Stock.AAPL), context));
    }

    private static DataContext context(double[] tte, double[] bnp) {
        return SyntheticContexts.of(Map.of(Stock.TTE, new ArrayVector(tte), Stock.BNP, new ArrayVector(bnp)));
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
