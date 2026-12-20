package org.fin.definitions.strategies.pairs;

import org.fin.definitions.spread.HedgeSpread;
import org.fin.definitions.strategies.WeightedScore;
import org.fin.definitions.strategies.WeightedScore.Component;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.descriptive.DescriptiveStatistics;
import org.statistics.frequentist.hypothesis.unitroot.AdfResult;
import org.statistics.frequentist.hypothesis.unitroot.AugmentedDickeyFullerTest;
import org.statistics.frequentist.hypothesis.unitroot.DeterministicTerms;
import org.statistics.frequentist.hypothesis.unitroot.EngleGrangerResult;
import org.statistics.frequentist.modelselection.InformationCriterion;

import java.util.List;
import java.util.OptionalDouble;

/**
 * Fiabilité d'une paire déjà retenue par Engle-Granger, à partir de ce que ce test n'a pas utilisé.
 * Ne découpe pas les données : l'appelant fournit les résultats sur la fenêtre entière, sur la période
 * d'estimation, et les séries de la période de contrôle (postérieure, disjointe).
 * <p>
 * Le spread de contrôle est calculé avec α, β de l'estimation, figés, comme en trading réel.
 * <ol>
 *   <li><b>Dérive réalisée</b> : d = |moyenne du spread de contrôle| / σ. Une calibration encore valable garde
 *       le spread centré sur 0. Filtre : d ≥ maxDriftSigmas. Score : 1 − d / maxDriftSigmas.</li>
 *   <li><b>ADF de contrôle</b> (sans constante, N = 1, β connu à l'avance) : score 1 − p, <b>sans filtre</b> —
 *       sur une période de contrôle courte, sa puissance est trop faible pour éliminer.</li>
 *   <li><b>Vitesse</b> : min(1, (T / demi-vie) / targetHalfLives), sur la fenêtre entière.</li>
 * </ol>
 * Score = moyenne géométrique pondérée ({@link WeightedScore}). Heuristique ordinale pour classer les paires,
 * pas une probabilité : à valider par backtest (le P&L réalisé doit croître avec le score).
 */
public final class PairReliability {

    private static final Logger log = LoggerFactory.getLogger(PairReliability.class);
    private static final String LOG_TAG = "[PAIR RELIABILITY]";

    private final AugmentedDickeyFullerTest adf = new AugmentedDickeyFullerTest();

    private final double maxDriftSigmas;
    private final double targetHalfLives;
    private final double driftWeight;
    private final double controlAdfWeight;
    private final double speedWeight;

    /** Défauts : dérive &lt; 1σ, cible 40 demi-vies, poids 0,5 / 0,2 / 0,3. */
    public PairReliability() {
        this(1.0, 40.0, 0.5, 0.2, 0.3);
    }

    /**
     * @param maxDriftSigmas   dérive réalisée du spread de contrôle, en σ, à partir de laquelle la paire est rejetée (&gt; 0)
     * @param targetHalfLives  nombre de demi-vies dans l'échantillon donnant un score de vitesse de 1 (&gt; 0)
     * @param driftWeight      poids de la dérive réalisée (≥ 0)
     * @param controlAdfWeight poids de l'ADF de contrôle (≥ 0) ; à augmenter si la période de contrôle est longue
     * @param speedWeight      poids de la vitesse (≥ 0) ; au moins un poids &gt; 0
     */
    public PairReliability(double maxDriftSigmas, double targetHalfLives,
                           double driftWeight, double controlAdfWeight, double speedWeight) {
        requirePositive(maxDriftSigmas, "maxDriftSigmas");
        requirePositive(targetHalfLives, "targetHalfLives");
        this.maxDriftSigmas = maxDriftSigmas;
        this.targetHalfLives = targetHalfLives;
        this.driftWeight = driftWeight;
        this.controlAdfWeight = controlAdfWeight;
        this.speedWeight = speedWeight;
        // Valide les poids une fois (≥ 0, finis, somme > 0).
        WeightedScore.geometricMean(components(1.0, 1.0, 1.0));
    }

    /**
     * Score de fiabilité dans [0, 1], ou vide si la paire échoue à un filtre.
     *
     * @param full       Engle-Granger sur la fenêtre entière (σ, demi-vie : la calibration tradée)
     * @param estimation Engle-Granger sur la période d'estimation (α, β figés pour le contrôle)
     * @param yControl   série dependent sur la période de contrôle
     * @param xControl   série hedge sur la période de contrôle, mêmes instants
     */
    public OptionalDouble evaluate(EngleGrangerResult full, EngleGrangerResult estimation,
                                   Vector yControl, Vector xControl) {
        log.trace("{} evaluateStart controlSize={}", LOG_TAG, yControl.size());
        AdfResult fullAdf = full.adfResult();
        double halfLife = fullAdf.halfLife();
        if (!(Double.isFinite(halfLife) && halfLife > 0)) {
            log.debug("{} pairRejected reason=undefinedHalfLife gamma={}", LOG_TAG, fullAdf.gamma());
            return OptionalDouble.empty();
        }

        Vector controlSpread = spread(yControl, xControl, estimation.alpha(), estimation.beta());

        // 1. Dérive réalisée : le spread figé est-il toujours centré sur 0 ?
        double drift = Math.abs(DescriptiveStatistics.mean(controlSpread)) / full.sigma();
        if (drift >= maxDriftSigmas) {
            log.debug("{} pairRejected reason=driftedOutOfSample driftSigmas={}", LOG_TAG, drift);
            return OptionalDouble.empty();
        }

        // 2. ADF de contrôle, en score seulement.
        double controlPValue = adf.test(controlSpread, DeterministicTerms.NONE, InformationCriterion.BIC, 1).pValue();

        // 3. Vitesse.
        double speed = Math.min(1.0, fullAdf.sampleSize() / halfLife / targetHalfLives);

        double score = WeightedScore.geometricMean(components(1.0 - drift / maxDriftSigmas, 1.0 - controlPValue, speed));
        log.debug("{} evaluateCompleted score={} driftSigmas={} controlPValue={} speed={}",
                LOG_TAG, score, drift, controlPValue, speed);
        return OptionalDouble.of(score);
    }

    private List<Component> components(double drift, double controlAdf, double speed) {
        return List.of(
                new Component("realizedDrift", driftWeight, drift),
                new Component("controlAdf", controlAdfWeight, controlAdf),
                new Component("speed", speedWeight, speed));
    }

    private static Vector spread(Vector y, Vector x, double alpha, double beta) {
        double[] values = new double[y.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = HedgeSpread.value(y.getValue(i), x.getValue(i), alpha, beta);
        }
        return new ArrayVector(values);
    }

    private static void requirePositive(double value, String name) {
        if (!(value > 0) || Double.isInfinite(value)) {
            log.error("{} invalidArgument reason=nonPositive name={} value={}", LOG_TAG, name, value);
            throw new IllegalArgumentException(name + " must be strictly positive and finite");
        }
    }
}
