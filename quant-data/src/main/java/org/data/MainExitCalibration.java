package org.data;

import org.fin.backtest.Backtest;
import org.fin.backtest.StrategyPerformance;
import org.fin.context.DataContext;
import org.fin.context.DataContextException;
import org.fin.instruments.Instrument;
import org.fin.strategies.Candidate;
import org.fin.strategies.StrategyBook;
import org.fin.strategies.pairs.PairReliability;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.fin.strategies.pairs.PairTradingStrategy;
import org.fin.strategies.pairs.PairValidity;
import org.math.optimizer.GridSearchOptimizer;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.modelselection.InformationCriterion;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Cherche un plateau du Sharpe annualisé, frais déduits, sur les deux stops du pairs trading ({@link PairValidity}) :
 * rupture (zStop) et dérive (maxDriftScore). Période, domaine et frais sont ceux de {@link MainBacktest}.
 * <p>
 * Le réglage trouvé est ajusté sur cette période : à vérifier une seule fois sur une autre avant de l'adopter.
 */
public class MainExitCalibration {

    private static final Logger log = LoggerFactory.getLogger(MainExitCalibration.class);
    private static final String LOG_TAG = "[MAIN EXIT CALIBRATION]";

    // --- Paramètres de la recherche ---
    /** Valeurs croissantes, au-dessus du |z| d'entrée (2). */
    private static final Vector Z_STOPS = ArrayVector.of(3, 4, 5, 6);
    private static final Vector MAX_DRIFT_SCORES = ArrayVector.of(1, 2, 3, 4, 5);
    /** Réglages actuels, présents dans la grille : leur Sharpe est loggé à côté de celui du réglage retenu. */
    private static final Vector REFERENCE = ArrayVector.of(PairValidity.DEFAULT_Z_STOP, PairValidity.DEFAULT_MAX_DRIFT_SCORE);
    /** Écart maximal du Sharpe avec chaque voisine pour parler de plateau (0,3 = 30 %). */
    private static final double MAX_DROP = 0.30;

    public static void main(String[] args) throws DataContextException {
        List<Instrument> instruments = MainBacktest.instruments();
        calibrate(MainBacktest.load(instruments, null), instruments, MainBacktest.start());
    }

    /** @return zStop et maxDriftScore, ou null s'il n'y a pas de plateau */
    static Vector calibrate(Backtest<PairTradingCalibration> backtest, List<Instrument> instruments, long start) {
        // Le screen ne dépend pas des stops : le premier backtest le calcule, les autres le relisent.
        Map<Long, List<Candidate<PairTradingCalibration>>> screens = new HashMap<>();
        Map<Vector, Double> sharpes = new HashMap<>();
        Vector best = new GridSearchOptimizer(List.of(Z_STOPS, MAX_DRIFT_SCORES), MAX_DROP).optimize(stops -> {
            StrategyBook<PairTradingCalibration> book = backtest.execute(new SharedScreenStrategy(instruments, stops, screens));
            double sharpe = StrategyPerformance.sharpe(book, backtest.getFullContext(), start, MainBacktest.AMOUNT_PER_DEAL, MainBacktest.COST_RATE);
            sharpes.put(stops, sharpe);
            log.info("{} combinationTested zStop={} maxDriftScore={} closedDeals={} openDeals={} sharpe={}", LOG_TAG,
                    stops.getValue(0), stops.getValue(1), book.getClosePositions().size(), book.getOpenPositions().size(), sharpe);
            return -sharpe;
        });
        log.info("""
                        {} calibrationCompleted
                          plateau    found={} best={} sharpe={} maxDrop={}
                          reference  stops={} sharpe={}
                          sharpe     zStop \\ maxDriftScore
                        {}""", LOG_TAG,
                best != null, best, best == null ? "n/a" : format(sharpes.get(best)).strip(), MAX_DROP,
                REFERENCE, format(sharpes.get(REFERENCE)).strip(), table(sharpes));
        return best;
    }

    /** Une ligne par zStop, une colonne par maxDriftScore. */
    private static String table(Map<Vector, Double> sharpes) {
        String header = " ".repeat(19) + row(MAX_DRIFT_SCORES.toArray());
        return header + "\n" + Arrays.stream(Z_STOPS.toArray())
                .mapToObj(zStop -> " ".repeat(13) + format(zStop) + row(Arrays.stream(MAX_DRIFT_SCORES.toArray())
                        .map(maxDriftScore -> sharpes.get(ArrayVector.of(zStop, maxDriftScore))).toArray()))
                .collect(Collectors.joining("\n"));
    }

    private static String row(double[] values) {
        return Arrays.stream(values).mapToObj(MainExitCalibration::format).collect(Collectors.joining());
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%8.3f", value);
    }

    /** Stratégie de {@link MainBacktest} avec d'autres stops, dont les screens d'une même date sont partagés entre instances. */
    private static final class SharedScreenStrategy extends PairTradingStrategy {

        private final Map<Long, List<Candidate<PairTradingCalibration>>> screens;

        private SharedScreenStrategy(List<Instrument> instruments, Vector stops, Map<Long, List<Candidate<PairTradingCalibration>>> screens) {
            super(instruments, MainBacktest.SIGNIFICANCE, InformationCriterion.BIC, DEFAULT_ENTRY_Z_SCORE,
                    DEFAULT_MIN_HALF_LIVES_IN_SAMPLE, DEFAULT_CONTROL_SHARE, new PairReliability(),
                    new PairValidity(stops.getValue(0), stops.getValue(1)));
            this.screens = screens;
        }

        @Override
        public List<Candidate<PairTradingCalibration>> screen(DataContext context) {
            return screens.computeIfAbsent(context.getEnd(), end -> super.screen(context));
        }
    }
}
