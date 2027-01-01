package org.fin.backtest;

import org.fin.candles.Candle;
import org.fin.context.DataContextException;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.loading.DataLoader;
import org.fin.loading.VectorDataLoader;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.pairs.PairReliability;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.fin.strategies.pairs.PairTradingStrategy;
import org.fin.strategies.pairs.PairValidity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;
import org.statistics.modelselection.InformationCriterion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérifie le coût d'un réglage des stops sur une paire simulée cointégrée, graine fixe. */
@DisplayName("Coût d'un réglage des stops")
class PairStrategyGridSearchTest {

    private static final List<Instrument> PAIR = List.of(Stock.TTE, Stock.BNP);
    private static final long START = utc("2023-01-02");
    private static final long END = utc("2023-07-01");

    private static Backtest<PairTradingCalibration> backtest;

    @BeforeAll
    static void load() throws DataContextException {
        backtest = new Backtest<>(START, END, new LastObservationCarriedForwardStrategy(5 * 86_400L, 0.0),
                List.of(new CointegratedLoader()), PAIR, TimeFrame.D, null);
    }

    // Deux réglages différents : l'ordre des stops dans le vecteur compte
    @ParameterizedTest(name = "zStop={0} maxDriftScore={1}")
    @CsvSource({"4, 3", "3, 1"})
    @DisplayName("Renvoie l'opposé du Sharpe du backtest fait avec ces stops")
    void shouldReturnOppositeOfSharpe(double zStop, double maxDriftScore) {
        StrategyBook<PairTradingCalibration> book = backtest.execute(new PairTradingStrategy(PAIR, 0.05, InformationCriterion.BIC,
                2, 20, 0.30, new PairReliability(), new PairValidity(zStop, 10, maxDriftScore, 2, 2)));
        double sharpe = StrategyPerformance.sharpe(book, backtest.getFullContext(), START, 1000, 0.001);

        double cost = new PairStrategyGridSearch(PAIR, backtest, 0.05, 1000, 0.001).apply(ArrayVector.of(zStop, maxDriftScore));

        assertTrue(Double.isFinite(sharpe), "sharpe=" + sharpe);
        assertEquals(-sharpe, cost);
    }

    // Chaque instance neuve refait ses screens ; l'instance partagée relit ceux du premier réglage
    @Test
    @DisplayName("Partager le screen entre les réglages ne change aucun coût")
    void shouldReturnSameCostsWithSharedScreen() {
        List<Vector> settings = List.of(ArrayVector.of(4, 3), ArrayVector.of(3, 1), ArrayVector.of(6, 5), ArrayVector.of(4, 3));
        PairStrategyGridSearch shared = new PairStrategyGridSearch(PAIR, backtest, 0.05, 1000, 0.001);

        List<Double> costs = settings.stream().map(shared).toList();

        assertEquals(settings.stream().map(stops -> new PairStrategyGridSearch(PAIR, backtest, 0.05, 1000, 0.001).apply(stops)).toList(), costs);
        assertEquals(3, new HashSet<>(costs).size(), "costs=" + costs);
    }

    @Test
    @DisplayName("Sans aucun deal, le coût est NaN")
    void shouldReturnNaNWithoutDeal() {
        double cost = new PairStrategyGridSearch(PAIR, backtest, 1e-300, 1000, 0.001).apply(ArrayVector.of(4.0, 3.0));

        assertTrue(Double.isNaN(cost), "cost=" + cost);
    }

    private static long utc(String day) {
        return TimeTools.fromDayStringToLong(day, ZoneIdEnum.UTC);
    }

    /** BNP suit une marche aléatoire, TotalEnergies la suit avec un écart qui revient vers 0 (AR(1), φ = 0,8). */
    private static final class CointegratedLoader implements DataLoader {

        private final Map<Instrument, List<Candle>> candles = new HashMap<>();

        private CointegratedLoader() {
            List<Long> dates = VectorDataLoader.validDates(Stock.TTE, TimeFrame.D, START - 800 * 86_400L, END);
            Random random = new Random(7);
            List<Candle> tte = new ArrayList<>();
            List<Candle> bnp = new ArrayList<>();
            double walk = 100;
            double gap = 0;
            for (long date : dates) {
                walk += random.nextGaussian();
                gap = 0.8 * gap + random.nextGaussian();
                bnp.add(candle(Stock.BNP, date, walk));
                tte.add(candle(Stock.TTE, date, walk + gap));
            }
            candles.put(Stock.TTE, tte);
            candles.put(Stock.BNP, bnp);
        }

        private static Candle candle(Instrument instrument, long timestamp, double price) {
            return Candle.ofAny(instrument, timestamp, price, price, price, price, 0.0);
        }

        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) {
            return candles.get(instrument).stream().filter(c -> c.timestamp() >= start && c.timestamp() <= end).toList();
        }

        @Override
        public String getLabel() {
            return "cointegrated";
        }

        @Override
        public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> loaded) {
        }
    }
}
