package org.fin.strategies.pairs;

import org.fin.chart.CandleChart;
import org.fin.instruments.Instrument;
import org.fin.instruments.InstrumentService;
import org.fin.context.DataContext;
import org.fin.context.DataContextSplitter;
import org.fin.context.TemporalSplit;
import org.fin.strategies.Candidate;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.fin.strategies.Strategy;
import org.fin.strategies.Validity;
import org.math.vector.Vector;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.hypothesis.unitroot.AdfResult;
import org.statistics.hypothesis.unitroot.EngleGrangerResult;
import org.statistics.hypothesis.unitroot.EngleGrangerTest;
import org.statistics.modelselection.InformationCriterion;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Pairs trading sur spread cointégré (Engle-Granger).
 * <p>
 * {@link #screen} retient les paires dont la relation est exploitable (cointégrée, retour à la moyenne
 * assez rapide) ; le signal d'entrée (z-score du spread) est évalué par {@link #strength}.
 * Les séries du {@link DataContext} sont supposées alignées sur les mêmes instants.
 * <p>
 * Une instance travaille sur un univers d'instruments fixe (ex. un secteur) : seules ses paires sont testées, quel que
 * soit le nombre d'instruments du contexte. Pour plusieurs secteurs, une instance par univers.
 */
public class PairTradingStrategy implements Strategy<PairTradingCalibration> {

    private static final Logger log = LoggerFactory.getLogger(PairTradingStrategy.class);
    private static final String LOG_TAG = "[PAIR TRADING STRATEGY]";

    /** Seuil de la p-value Engle-Granger par défaut. */
    public static final double DEFAULT_SIGNIFICANCE = 0.05;
    /** |z| d'entrée par défaut, en écarts-types du spread. */
    public static final double DEFAULT_ENTRY_Z_SCORE = 2.0;
    /**
     * Nombre minimal de demi-vies dans l'échantillon par défaut. Simulation sur 1 an journalier :
     * ≤ 20 retire une partie des fausses paires sans perdre de vraies paires ; au-delà, on perd aussi des vraies.
     */
    public static final double DEFAULT_MIN_HALF_LIVES_IN_SAMPLE = 20.0;
    /**
     * Nombre minimal de bougies pour tester une paire (un an en journalier). En dessous, l'ADF manque de puissance et
     * le filtre des demi-vies ne laisse passer que des paires très rapides.
     */
    public static final int MIN_SAMPLE_SIZE = 250;
    /** Part finale de la fenêtre réservée au contrôle hors échantillon par défaut. */
    public static final double DEFAULT_CONTROL_SHARE = 0.30;

    private final EngleGrangerTest engleGrangerTest = new EngleGrangerTest();
    private final double significance;
    private final InformationCriterion lagCriterion;
    private final double entryZScore;
    private final double minHalfLivesInSample;
    private final double controlShare;
    private final PairReliability pairReliability;
    private final PairValidity pairValidity;
    private final List<Instrument> universe;
    private final List<InstrumentPair> instrumentPairs;

    /**
     * Paramètres par défaut : 5 %, BIC, |z| ≥ 2, au moins 20 demi-vies dans l'échantillon, 30 % de contrôle,
     * {@link PairReliability} et {@link PairValidity} par défaut.
     *
     * @param universe instruments dont les paires sont testées, au moins deux distincts
     */
    public PairTradingStrategy(Collection<Instrument> universe) {
        this(universe, DEFAULT_SIGNIFICANCE, InformationCriterion.BIC, DEFAULT_ENTRY_Z_SCORE, DEFAULT_MIN_HALF_LIVES_IN_SAMPLE,
                DEFAULT_CONTROL_SHARE, new PairReliability(), new PairValidity());
    }

    /**
     * @param universe             instruments dont les paires sont testées, au moins deux distincts ; doivent tous être
     *                             présents dans le contexte de {@link #screen}
     * @param significance         seuil de la p-value Engle-Granger, dans ]0, 1[. À durcir quand on crible
     *                             beaucoup de paires : environ significance × nombre de tests faux positifs attendus
     * @param lagCriterion         critère de choix des retards de l'ADF sur le spread ; BIC est plus parcimonieux
     *                             (plus puissant), AIC garde plus de retards
     * @param entryZScore          |z| minimal du spread pour entrer, en écarts-types, &gt; 0 et &lt; zStop de
     *                             {@code pairValidity} (utilisé par {@link #strength})
     * @param minHalfLivesInSample nombre minimal de demi-vies dans l'échantillon (T / demi-vie), > 0 : assez de cycles
     *                             observés pour croire au retour à la moyenne. Ne protège pas des faux positifs
     *                             (la demi-vie vient du même γ̂ que le test)
     * @param controlShare         part finale de la durée du contexte réservée au contrôle hors échantillon, dans ]0, 1[ ;
     *                             la période d'estimation (le reste) est d'autant plus courte, donc moins puissante
     * @param pairReliability      filtres hors échantillon et stabilité, et score de {@code reliability()}
     * @param pairValidity         règles de {@link #validity} (rupture, péremption, dérive)
     */
    public PairTradingStrategy(Collection<Instrument> universe, double significance, InformationCriterion lagCriterion,
                               double entryZScore, double minHalfLivesInSample, double controlShare,
                               PairReliability pairReliability, PairValidity pairValidity) {
        if (universe == null || universe.stream().anyMatch(Objects::isNull)) {
            log.error("{} invalidArgument reason=nullUniverse", LOG_TAG);
            throw new NullPointerException("universe and its instruments must not be null");
        }
        List<Instrument> distinctUniverse = universe.stream().distinct().toList();
        if (distinctUniverse.size() < 2) {
            log.error("{} invalidArgument reason=universeTooSmall size={}", LOG_TAG, distinctUniverse.size());
            throw new IllegalArgumentException("universe needs at least two distinct instruments");
        }
        if (!(significance > 0 && significance < 1)) {
            log.error("{} invalidArgument reason=significanceOutOfRange significance={}", LOG_TAG, significance);
            throw new IllegalArgumentException("significance must be in ]0, 1[");
        }
        if (lagCriterion == null) {
            log.error("{} invalidArgument reason=nullLagCriterion", LOG_TAG);
            throw new NullPointerException("lagCriterion must not be null");
        }
        if (!(entryZScore > 0) || Double.isInfinite(entryZScore)) {
            log.error("{} invalidArgument reason=nonPositiveEntryZScore entryZScore={}", LOG_TAG, entryZScore);
            throw new IllegalArgumentException("entryZScore must be strictly positive and finite");
        }
        if (!(minHalfLivesInSample > 0) || Double.isInfinite(minHalfLivesInSample)) {
            log.error("{} invalidArgument reason=nonPositiveMinHalfLives minHalfLivesInSample={}", LOG_TAG, minHalfLivesInSample);
            throw new IllegalArgumentException("minHalfLivesInSample must be strictly positive and finite");
        }
        if (!(controlShare > 0 && controlShare < 1)) {
            log.error("{} invalidArgument reason=controlShareOutOfRange controlShare={}", LOG_TAG, controlShare);
            throw new IllegalArgumentException("controlShare must be in ]0, 1[");
        }
        if (pairReliability == null) {
            log.error("{} invalidArgument reason=nullPairReliability", LOG_TAG);
            throw new NullPointerException("pairReliability must not be null");
        }
        if (pairValidity == null) {
            log.error("{} invalidArgument reason=nullPairValidity", LOG_TAG);
            throw new NullPointerException("pairValidity must not be null");
        }
        if (!(entryZScore < pairValidity.zStop())) {
            log.error("{} invalidArgument reason=entryNotBelowStop entryZScore={} zStop={}", LOG_TAG, entryZScore, pairValidity.zStop());
            throw new IllegalArgumentException("entryZScore must be below zStop");
        }
        this.significance = significance;
        this.lagCriterion = lagCriterion;
        this.entryZScore = entryZScore;
        this.minHalfLivesInSample = minHalfLivesInSample;
        this.controlShare = controlShare;
        this.pairReliability = pairReliability;
        this.pairValidity = pairValidity;
        this.universe = distinctUniverse;
        this.instrumentPairs = InstrumentService.combine(distinctUniverse).stream()
                .map(m -> new InstrumentPair(m.getKey(), m.getValue()))
                .toList();
    }

    /** Univers d'instruments de cette instance, sans doublon. */
    public List<Instrument> universe() {
        return universe;
    }

    /**
     * Pour chaque paire de l'univers et chaque unité de temps, teste Engle-Granger dans les deux sens et garde
     * l'orientation de plus petite p-value ADF (heuristique : le test n'est pas symétrique). Une paire retenue sur
     * plusieurs unités de temps ne donne qu'un candidat, celui de plus haute fiabilité (même {@link PairKey}).
     */
    @Override
    public List<Candidate<PairTradingCalibration>> screen(DataContext context) {
        Objects.requireNonNull(context, "context must not be null");
        List<String> missing = universe.stream()
                .filter(instrument -> !context.getInstruments().contains(instrument))
                .map(Instrument::getTicker)
                .toList();
        if (!missing.isEmpty()) {
            log.error("{} invalidArgument reason=universeNotInContext missing={}", LOG_TAG, missing);
            throw new IllegalArgumentException("context lacks universe instruments " + missing);
        }
        log.trace("{} screenStart pairs={} timeFrames={}", LOG_TAG, instrumentPairs.size(), context.getTimeFrames().length);
        TemporalSplit split = DataContextSplitter.split(context, controlShare);
        Map<Object, Candidate<PairTradingCalibration>> best = new LinkedHashMap<>();
        for (TimeFrame timeFrame : context.getTimeFrames()) {
            int sampleSize = context.getSize(timeFrame);
            if (sampleSize < MIN_SAMPLE_SIZE) {
                log.debug("{} timeFrameSkipped reason=sampleTooShort timeFrame={} size={} minSize={}",
                        LOG_TAG, timeFrame, sampleSize, MIN_SAMPLE_SIZE);
                continue;
            }
            for (InstrumentPair instrumentPair : instrumentPairs) {
                Vector y = closes(context, instrumentPair.dependent(), timeFrame);
                Vector x = closes(context, instrumentPair.hedge(), timeFrame);
                EngleGrangerResult direct = engleGrangerTest.test(y, x, lagCriterion);
                EngleGrangerResult reverse = engleGrangerTest.test(x, y, lagCriterion);
                boolean keepDirect = direct.pValue() <= reverse.pValue();
                InstrumentPair oriented = keepDirect ? instrumentPair : instrumentPair.reversed();
                EngleGrangerResult engleGrangerResult = keepDirect ? direct : reverse;
                log.debug("{} orientationChosen dependent={} hedge={} timeFrame={} pDirect={} pReverse={}", LOG_TAG,
                        oriented.dependent().getTicker(), oriented.hedge().getTicker(), timeFrame, direct.pValue(), reverse.pValue());
                if (!isExploitable(engleGrangerResult, oriented, timeFrame)) {
                    continue;
                }
                OptionalDouble reliability = reliability(split, oriented, timeFrame, engleGrangerResult);
                if (reliability.isPresent()) {
                    PairTradingCalibration calibration = from(engleGrangerResult, oriented, timeFrame, context.getEnd(),
                            reliability.getAsDouble());
                    best.merge(calibration.key(), new PairCandidate(calibration, context.getEnd()), PairTradingStrategy::mostReliable);
                }
            }
        }
        List<Candidate<PairTradingCalibration>> candidates = List.copyOf(best.values());
        log.debug("{} screenCompleted candidates={}", LOG_TAG, candidates.size());
        return candidates;
    }

    /** Garde, entre deux candidats d'une même paire (unités de temps différentes), celui de plus haute fiabilité. */
    private static Candidate<PairTradingCalibration> mostReliable(Candidate<PairTradingCalibration> kept,
                                                                  Candidate<PairTradingCalibration> other) {
        return other.getCalibration().reliability() > kept.getCalibration().reliability() ? other : kept;
    }

    /**
     * Évalue {@link PairValidity} sur les seules bougies postérieures à {@code calibration.at()}, isolées avec
     * {@link DataContextSplitter} : la fenêtre de calibration ne peut pas biaiser le contrôle en faveur de la paire.
     * L'appelant garantit que {@code history} ne contient pas de futur. Si {@code history} commence après la
     * calibration, il est pris en entier (l'âge est alors sous-estimé).
     */
    @Override
    public Validity validity(PairTradingCalibration calibration, DataContext history) {
        Objects.requireNonNull(calibration, "calibration must not be null");
        Objects.requireNonNull(history, "history must not be null");
        log.trace("{} validityStart dependent={} hedge={} at={}", LOG_TAG,
                calibration.dependent().getTicker(), calibration.hedge().getTicker(), calibration.at());
        if (calibration.at() >= history.getEnd()) {
            log.debug("{} validityCompleted validity={} reason=noDataAfterCalibration", LOG_TAG, Validity.VALID);
            return Validity.VALID;
        }
        DataContext afterCalibration = history;
        if (calibration.at() > history.getStart()) {
            afterCalibration = DataContextSplitter.split(history, calibration.at()).test();
        } else {
            log.warn("{} historyStartsAfterCalibration at={} start={}", LOG_TAG, calibration.at(), history.getStart());
        }
        try {
            Vector y = closes(afterCalibration, calibration.dependent(), calibration.timeFrame());
            Vector x = closes(afterCalibration, calibration.hedge(), calibration.timeFrame());
            Validity validity = pairValidity.validity(calibration, y, x);
            log.debug("{} validityCompleted validity={}", LOG_TAG, validity);
            return validity;
        } catch (IllegalStateException e) {
            log.debug("{} validityCompleted validity={} reason=noCompleteCandleAfterCalibration", LOG_TAG, Validity.VALID);
            return Validity.VALID;
        }
    }

    /**
     * Sens du spread à prendre : on parie sur son retour vers 0. z &lt; 0 (spread trop bas) : LONG spread
     * (+1 dependent, −β hedge) ; z &gt; 0 : SHORT spread. Les jambes s'en déduisent par
     * {@link PairTradingCalibration#legs}. À n'appeler que sur un signal ({@link #strength} &gt; 0).
     *
     * @throws IllegalStateException si z = 0 (aucun sens défini)
     */
    @Override
    public Side side(PairTradingCalibration calibration, DataContext history) {
        Objects.requireNonNull(calibration, "calibration must not be null");
        Objects.requireNonNull(history, "history must not be null");
        double z = lastZScore(calibration, history);
        Side direction = direction(z);
        log.debug("{} sideCompleted dependent={} hedge={} z={} direction={}", LOG_TAG,
                calibration.dependent().getTicker(), calibration.hedge().getTicker(), z, direction);
        return direction;
    }

    /** LONG spread si z &lt; 0, SHORT spread si z &gt; 0. */
    static Side direction(double z) {
        if (!(z < 0 || z > 0)) {
            log.error("{} noDirectionDefined z={}", LOG_TAG, z);
            throw new IllegalStateException("no direction defined when z = 0");
        }
        return z < 0 ? Side.LONG : Side.SHORT;
    }

    /**
     * Force d'entrée à partir du |z| de la dernière bougie de {@code history} : 0 sous {@code entryZScore},
     * puis linéaire jusqu'à 1 au zStop de {@link PairValidity}, 0 au-delà (relation jugée rompue).
     * Mesure le gain potentiel du retour à 0, pas le risque de rupture (porté par la fiabilité et {@link #validity}).
     */
    @Override
    public double strength(PairTradingCalibration calibration, DataContext history) {
        Objects.requireNonNull(calibration, "calibration must not be null");
        Objects.requireNonNull(history, "history must not be null");
        if (!pairValidity.hasTimeToEnter(calibration, candlesSinceCalibration(calibration, history))) {
            log.debug("{} strengthCompleted dependent={} hedge={} strength=0 reason=calibrationTooOld", LOG_TAG,
                    calibration.dependent().getTicker(), calibration.hedge().getTicker());
            return 0.0;
        }
        double z = lastZScore(calibration, history);
        double strength = strength(z, entryZScore, pairValidity.zStop());
        log.debug("{} strengthCompleted dependent={} hedge={} z={} strength={}", LOG_TAG,
                calibration.dependent().getTicker(), calibration.hedge().getTicker(), z, strength);
        return strength;
    }

    /** (|z| − entrée) / (zStop − entrée) sur [entrée, zStop[, 0 ailleurs. */
    static double strength(double z, double entryZScore, double zStop) {
        double distance = Math.abs(z);
        if (distance < entryZScore || distance >= zStop) {
            return 0.0;
        }
        return (distance - entryZScore) / (zStop - entryZScore);
    }

    /**
     * Pression de sortie : la position vise le retour du spread vers 0, la pression monte à mesure qu'il y revient.
     * Avec u = z courant compté du côté de l'entrée (positif tant que le spread n'a pas recroisé 0) :
     * 0 si u ≥ entryZScore, 1 − u / entryZScore entre les deux, 1 si u ≤ 0 (équilibre atteint ou dépassé).
     * Le côté d'entrée est le sens de la position : LONG spread ⇔ entrée sur z &lt; 0.
     * L'écartement au-delà de l'entrée n'est pas une pression de sortie : la rupture est traitée par {@link #validity}.
     */
    @Override
    public double sellPressure(OpenPosition<PairTradingCalibration> position, DataContext history) {
        Objects.requireNonNull(position, "position must not be null");
        Objects.requireNonNull(history, "history must not be null");
        PairTradingCalibration calibration = position.calibration();
        double z = lastZScore(calibration, history);
        double pressure = sellPressure(z * entrySign(position.direction()), entryZScore);
        log.debug("{} sellPressureCompleted dependent={} hedge={} z={} pressure={}", LOG_TAG,
                calibration.dependent().getTicker(), calibration.hedge().getTicker(), z, pressure);
        return pressure;
    }

    /** Les deux jambes sur la même échelle et le z-score du spread avec les seuils de cette instance, voir {@link PairChart}. */
    @Override
    public CandleChart getGraph(ClosePosition<PairTradingCalibration> deal, DataContext context) {
        return PairChart.of(deal, context, entryZScore, pairValidity.zStop());
    }

    /** Signe du z à l'entrée : −1 pour LONG spread (entré sur z &lt; 0), +1 pour SHORT spread. */
    static double entrySign(Side direction) {
        return direction == Side.LONG ? -1.0 : 1.0;
    }

    /** u = z compté du côté de l'entrée ; 1 − u / entrée, borné à [0, 1]. */
    static double sellPressure(double zOnEntrySide, double entryZScore) {
        return Math.max(0.0, Math.min(1.0, 1.0 - zOnEntrySide / entryZScore));
    }

    /**
     * Réestime la relation sur la période d'estimation et la confronte à la période de contrôle, toutes deux
     * issues de {@link DataContextSplitter} : aucune bougie de contrôle ne porte d'information en estimation,
     * quelle que soit l'unité de temps. Vide si une période n'a aucune bougie complète.
     */
    private OptionalDouble reliability(TemporalSplit split, InstrumentPair pair, TimeFrame timeFrame, EngleGrangerResult full) {
        try {
            Vector yEstimation = closes(split.estimation(), pair.dependent(), timeFrame);
            Vector xEstimation = closes(split.estimation(), pair.hedge(), timeFrame);
            Vector yControl = closes(split.test(), pair.dependent(), timeFrame);
            Vector xControl = closes(split.test(), pair.hedge(), timeFrame);
            EngleGrangerResult estimation = engleGrangerTest.test(yEstimation, xEstimation, lagCriterion);
            return pairReliability.evaluate(full, estimation, yControl, xControl);
        } catch (IllegalStateException e) {
            log.warn("{} pairRejected reason=emptySplitPeriod dependent={} hedge={} timeFrame={}",
                    LOG_TAG, pair.dependent().getTicker(), pair.hedge().getTicker(), timeFrame);
            return OptionalDouble.empty();
        }
    }

    /**
     * Partie de {@code history} postérieure à la calibration ; {@code history} entier s'il commence après
     * (l'âge est alors sous-estimé). Suppose {@code at} &lt; fin de {@code history}.
     */
    private static DataContext afterCalibration(PairTradingCalibration calibration, DataContext history) {
        if (calibration.at() > history.getStart()) {
            return DataContextSplitter.split(history, calibration.at()).test();
        }
        log.warn("{} historyStartsAfterCalibration at={} start={}", LOG_TAG, calibration.at(), history.getStart());
        return history;
    }

    /** Bougies complètes de l'unité de temps de la calibration écoulées depuis {@code at}. */
    private static int candlesSinceCalibration(PairTradingCalibration calibration, DataContext history) {
        if (calibration.at() >= history.getEnd()) {
            return 0;
        }
        try {
            return afterCalibration(calibration, history)
                    .getCandleTimeSerie(calibration.dependent(), calibration.timeFrame()).size();
        } catch (IllegalStateException e) {
            return 0;
        }
    }

    /** z-score du spread à la dernière bougie de {@code history}. */
    private static double lastZScore(PairTradingCalibration calibration, DataContext history) {
        Vector y = closes(history, calibration.dependent(), calibration.timeFrame());
        Vector x = closes(history, calibration.hedge(), calibration.timeFrame());
        return calibration.zScore(y.getValue(y.size() - 1), x.getValue(x.size() - 1));
    }

    private static Vector closes(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        return context.getCandleTimeSerie(instrument, timeFrame).getCloseTimeSerie().toVector();
    }

    /**
     * Cointégrée au seuil, retour à la moyenne progressif (−1 < γ̂ < 0) et assez de demi-vies dans l'échantillon.
     * γ̂ ≤ −1 : le spread sur-corrige (change de signe à chaque pas), demi-vie non définie.
     */
    private boolean isExploitable(EngleGrangerResult engleGrangerResult, InstrumentPair pair, TimeFrame timeFrame) {
        if (!engleGrangerResult.isCointegrated(significance)) {
            return false;
        }
        AdfResult adf = engleGrangerResult.adfResult();
        if (!(adf.gamma() > -1.0 && adf.gamma() < 0.0)) {
            log.debug("{} pairRejected reason=noProgressiveReversion dependent={} hedge={} timeFrame={} gamma={}",
                    LOG_TAG, pair.dependent().getTicker(), pair.hedge().getTicker(), timeFrame, adf.gamma());
            return false;
        }
        double halfLife = adf.halfLife();
        double halfLivesInSample = adf.sampleSize() / halfLife;
        if (!(Double.isFinite(halfLife) && halfLivesInSample >= minHalfLivesInSample)) {
            log.debug("{} pairRejected reason=tooFewHalfLives dependent={} hedge={} timeFrame={} halfLife={} halfLivesInSample={}",
                    LOG_TAG, pair.dependent().getTicker(), pair.hedge().getTicker(), timeFrame, halfLife, halfLivesInSample);
            return false;
        }
        return true;
    }

    private PairTradingCalibration from(EngleGrangerResult engleGrangerResult, InstrumentPair instrumentPair, TimeFrame timeFrame, long at,
                                        double reliability) {
        return new PairTradingCalibration(
                instrumentPair.dependent(),
                instrumentPair.hedge(),
                timeFrame,
                engleGrangerResult.alpha(),
                engleGrangerResult.beta(),
                engleGrangerResult.sigma(),
                engleGrangerResult.adfResult().halfLife(),
                at,
                reliability
        );
    }
}
