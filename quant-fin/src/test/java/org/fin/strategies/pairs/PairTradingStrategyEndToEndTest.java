package org.fin.strategies.pairs;

import org.fin.candles.CandleTimeSerie;
import org.fin.context.DataContext;
import org.fin.context.FullDataContext;
import org.fin.context.SliceDataContext;
import org.fin.context.SyntheticContexts;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.strategies.Candidate;
import org.fin.strategies.Side;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.timeserie.TimeFrame;
import org.statistics.timeseries.SimulatedSeries;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de bout en bout de {@link PairTradingStrategy} sur des bougies journalières synthétiques chargées par le vrai
 * pipeline ({@link SyntheticContexts}). Vraie loi : x marche aléatoire (σ = 1), y = 10 + 1,5·x + u, u AR(1) φ = 0,8
 * (demi-vie ≈ 3,1 bougies). 520 bougies : calibration sur les 500 premières, les 20 suivantes jouent le rôle de
 * l'historique postérieur (âge 20 ≤ 10 − 2 demi-vies : l'entrée reste permise).
 * <p>
 * Ces tests vérifient l'enchaînement, pas la puissance statistique : la graine est fixée (1) et le résultat est
 * déterministe. Mesuré sur les graines 1 à 40 (même loi) : la vraie paire est retenue 38 fois, l'orientation, β et la
 * demi-vie sont justes à chaque fois, mais {@code isStillValid} la juge rompue 3 fois sur 38 sans rupture réelle, et
 * deux marches indépendantes ({@link SyntheticContexts#independent}) passent le screen 2 fois sur 40. Changer la graine
 * peut donc faire échouer un test sans que le code soit en cause.
 */
@DisplayName("Stratégie de paires de bout en bout sur bougies synthétiques")
class PairTradingStrategyEndToEndTest {

    private static final int SIZE = 520;
    private static final int CALIBRATION_SIZE = 500;
    private static final long ONE_DAY = 86_400;
    private static final double ALPHA = 10.0;
    private static final double BETA = 1.5;
    private static final double PHI = 0.8;
    private static final long SEED = 1L;
    private static final Instrument Y = Stock.AI;
    private static final Instrument X = Stock.TTE;
    private static final Instrument Z = Stock.BNP;

    private PairTradingStrategy strategy;

    @BeforeEach
    void setUp() {
        strategy = new PairTradingStrategy(List.of(Y, X));
    }

    /** Clôtures (y, x) de la vraie loi ; y est décalé de {@code shift} après la calibration. */
    private static Map<Instrument, Vector> closes(double shift) {
        RandomGenerator random = SyntheticContexts.random(SEED);
        Vector x = SimulatedSeries.randomWalk(SIZE, SyntheticContexts.START_PRICE, 1.0, random);
        double[] y = SimulatedSeries.cointegrated(x, ALPHA, BETA, PHI, 1.0, random).toArray();
        for (int t = CALIBRATION_SIZE; t < SIZE; t++) {
            y[t] += shift;
        }
        Map<Instrument, Vector> closes = new LinkedHashMap<>();
        closes.put(Y, new ArrayVector(y));
        closes.put(X, x);
        return closes;
    }

    /**
     * Même historique, dernière clôture de y forcée à {@code zScore} écarts-types de la calibration estimée :
     * y = α̂ + β̂·x + z·σ̂. On vise le spread estimé, pas le vrai : une erreur de 0,1 sur β̂ décale déjà le vrai
     * spread de 0,1 × 100 = 10, soit plus de 4σ.
     */
    private static FullDataContext withLastZScore(Map<Instrument, Vector> closes, PairTradingCalibration calibration, double zScore) {
        double[] y = closes.get(Y).toArray();
        double xLast = closes.get(X).getValue(SIZE - 1);
        y[SIZE - 1] = calibration.alpha() + calibration.beta() * xLast + zScore * calibration.sigma();
        Map<Instrument, Vector> forced = new LinkedHashMap<>(closes);
        forced.put(Y, new ArrayVector(y));
        return SyntheticContexts.of(forced);
    }

    /** Les 500 premières bougies du contexte, vue sans futur : la tranche finit à la clôture de la 500e. */
    private static DataContext calibrationWindow(FullDataContext full) {
        CandleTimeSerie serie = full.getCandleTimeSerie(Y, TimeFrame.D);
        return new SliceDataContext(full.getStart(), serie.getTimestamp(CALIBRATION_SIZE - 1) + ONE_DAY, full);
    }

    private PairTradingCalibration calibrate(FullDataContext full) {
        return strategy.screen(calibrationWindow(full)).get(0).getCalibration();
    }

    @Test
    @DisplayName("Ne retient que la paire cointégrée d'un univers mixte")
    void screenShouldKeepOnlyCointegratedPair() {
        PairTradingStrategy mixedStrategy = new PairTradingStrategy(List.of(Y, X, Z));
        FullDataContext context = SyntheticContexts.mixed(Y, X, Z, CALIBRATION_SIZE, ALPHA, BETA, PHI, SEED);

        List<Candidate<PairTradingCalibration>> candidates = mixedStrategy.screen(context);

        assertEquals(1, candidates.size());
        assertEquals(new PairKey(Y, X), candidates.get(0).key());
    }

    @Test
    @DisplayName("Ne retient aucune paire de marches aléatoires indépendantes")
    void screenShouldRejectIndependentPair() {
        FullDataContext context = SyntheticContexts.independent(Y, X, CALIBRATION_SIZE, SEED);

        assertTrue(strategy.screen(context).isEmpty());
    }

    /** Avec cette graine, le sens y sur x a la plus petite p-value : β̂ estime directement β. */
    @Test
    @DisplayName("Retrouve l'orientation, β et la demi-vie de la vraie loi")
    void screenShouldRecoverTrueParameters() {
        PairTradingCalibration calibration = calibrate(SyntheticContexts.of(closes(0.0)));

        assertEquals(Y, calibration.dependent());
        assertEquals(BETA, calibration.beta(), 0.1);
        assertEquals(-Math.log(2) / Math.log(PHI), calibration.halfLife(), 3.0);
    }

    @Test
    @DisplayName("La relation reste valide quand le processus continue")
    void isStillValidShouldHoldOnSameProcess() {
        FullDataContext full = SyntheticContexts.of(closes(0.0));

        assertTrue(strategy.isStillValid(calibrate(full), full));
    }

    /** Saut de 20 sur y après la calibration : σ du spread ≈ 1/√(1 − 0,64) ≈ 1,67, |z| ≈ 12 au-delà du zStop 4. */
    @Test
    @DisplayName("La relation est rompue après un saut de niveau sur y")
    void isStillValidShouldFailAfterLevelShift() {
        FullDataContext full = SyntheticContexts.of(closes(20.0));

        assertFalse(strategy.isStillValid(calibrate(full), full));
    }

    /** z final forcé à 3 : force = (3 − 2) / (4 − 2) = 0,5 ; spread trop haut donc SHORT spread. */
    @Test
    @DisplayName("Signal d'entrée short après un écart de 3σ")
    void strengthShouldSignalAfterThreeSigmaGap() {
        Map<Instrument, Vector> closes = closes(0.0);
        PairTradingCalibration calibration = calibrate(SyntheticContexts.of(closes));
        FullDataContext history = withLastZScore(closes, calibration, 3.0);

        assertEquals(0.5, strategy.strength(calibration, history), 1e-9);
        assertEquals(Side.SHORT, strategy.side(calibration, history));
    }

    @Test
    @DisplayName("Aucun signal quand le spread final est à l'équilibre")
    void strengthShouldBeZeroAtEquilibrium() {
        Map<Instrument, Vector> closes = closes(0.0);
        PairTradingCalibration calibration = calibrate(SyntheticContexts.of(closes));

        assertEquals(0.0, strategy.strength(calibration, withLastZScore(closes, calibration, 0.0)), 0.0);
    }
}
