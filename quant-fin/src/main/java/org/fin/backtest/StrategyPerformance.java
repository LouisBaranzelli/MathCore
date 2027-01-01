package org.fin.backtest;

import org.fin.candles.Candle;
import org.fin.context.CandleTimeGrid;
import org.fin.context.DataContext;
import org.fin.indicators.AnnualizedSharpe;
import org.fin.indicators.MarketSummary;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.fin.strategies.StrategyBook;
import org.math.vector.ArrayVector;
import org.math.vector.SliceVector;
import org.math.vector.Vector;
import org.series.timegrid.SliceTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.dependence.Correlation;
import org.statistics.descriptive.DescriptiveStatistics;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Résume dans les logs la performance d'une stratégie dans le temps : les gains de tous les deals, clôturés ou encore
 * ouverts, sont additionnés à chaque bougie, puis mesurés sur cette seule série. Les covariances entre deals sont donc
 * prises en compte, contrairement à {@link DealPerformance}, où chaque deal est une observation.
 * <p>
 * Chaque deal reçoit le même montant, sans limite sur le nombre de deals ouverts ensemble : la mesure juge les signaux,
 * pas un compte réel.
 */
public final class StrategyPerformance {

    private static final Logger log = LoggerFactory.getLogger(StrategyPerformance.class);
    private static final String LOG_TAG = "[STRATEGY PERFORMANCE]";

    /** Deux gains, le minimum pour une variance d'échantillon. */
    private static final int MIN_GAINS = 2;

    /** Nombre de tranches de la période dans le tableau des gains. */
    private static final int GAIN_SLICES = 10;

    /** Seuils du t des tranches : sous le premier, instable ; à partir du second, stable. */
    private static final double UNSTABLE_BELOW = 1;
    private static final double STABLE_FROM = 2;

    private final DataContext context;
    private final TimeFrame timeFrame;
    private final TimeGrid grid;
    /** Dernière bougie clôturée au début : sa clôture est le premier prix, son propre gain n'est pas mesuré. */
    private final int base;
    private final double amountPerDeal;
    private final double costRate;

    /** Par bougie, de {@code base + 1} à la dernière. */
    private final double[] gains;
    private final double[] openDeals;
    private double totalCosts;

    private StrategyPerformance(DataContext context, TimeFrame timeFrame, long start, double amountPerDeal, double costRate) {
        CandleTimeGrid candleGrid = context.getTimeGrid(timeFrame);
        this.context = context;
        this.timeFrame = timeFrame;
        this.grid = candleGrid.grid();
        this.base = Math.max(0, candleGrid.lastClosedIndex(start));
        this.amountPerDeal = amountPerDeal;
        this.costRate = costRate;
        this.gains = new double[grid.size() - 1 - base];
        this.openDeals = new double[gains.length];
    }

    /**
     * Logge en un seul message, une ligne par thème, frais déduits et dans l'unité de {@code amountPerDeal} :
     * <ul>
     * <li>{@code deals} : nombre de deals, et nombre moyen et maximal de deals ouverts ensemble. Le rendement et la durée
     * par deal sont dans {@link DealPerformance} ;</li>
     * <li>{@code backtest} : le budget maximal {@code maxBudget} est le nombre maximal de deals ouverts ensemble ×
     * {@code amountPerDeal}, fixe sur toute la période, sans réinvestir les gains. Il n'est connu qu'après coup et sert à
     * exprimer en % le gain total et la perte maximale, NaN sans deal ;</li>
     * <li>{@code drawdown} : plus forte baisse du gain cumulé depuis son plus haut, 0 au départ, en montant, en % du
     * budget et en % du gain total (n/a si ce gain n'est pas positif), et plus haut du gain cumulé ({@code peak}) ;</li>
     * <li>{@code sharpe} : Sharpe annualisé des gains par bougie (voir {@link AnnualizedSharpe}), les bougies sans deal
     * comptant pour 0, et fourchette de ± une {@linkplain AnnualizedSharpe#standardError erreur standard}, soit une
     * confiance d'environ 68 %. Corrélation des gains avec les rendements du marché, moyenne des instruments du contexte
     * comme dans {@link MarketSummary}, NaN si l'une des deux séries est constante ;</li>
     * <li>{@code stability} : voir {@link #verdict}, sur les gains des tranches du tableau ;</li>
     * <li>{@code gains} : la période découpée en 10 tranches de même nombre de bougies, à une près (une par bougie
     * s'il y en a moins de 10), avec la date de début et le gain de chacune. Les gains étant comptés bougie par bougie,
     * une perte tombe dans la tranche où elle a lieu, pas dans celle de la clôture du deal.</li>
     * </ul>
     * {@code amountPerDeal} est réparti entre les jambes selon {@link OpenPosition#entryShare}, comme dans
     * {@link ClosePosition#dealReturn()}. Les quantités restent fixes jusqu'à la sortie ; la variation du taux de change
     * pendant le deal est ignorée.
     * <p>
     * Un deal est valorisé chaque jour à la clôture du contexte, y compris à l'entrée et à la sortie. Les frais d'entrée
     * comptent à la première bougie portée, ceux de sortie à la bougie de sortie. Un deal encore ouvert est valorisé à
     * la dernière clôture, sans frais de sortie.
     *
     * @param context       contexte d'une seule unité de temps, contenant les bougies d'entrée et de sortie des deals :
     *                      le contexte complet du backtest, car un deal ouvert dès {@code start} l'est au prix de la
     *                      bougie précédente
     * @param start         début de la mesure, epoch secondes
     * @param amountPerDeal montant investi par deal, toutes jambes comprises, &gt; 0
     * @param costRate      frais par ordre, en fraction du montant de l'ordre (0,001 = 0,1 %), ≥ 0
     * @throws IllegalArgumentException si un argument est invalide, ou si la bougie d'entrée ou de sortie d'un deal est
     *                                  absente du contexte ou antérieure à la période mesurée,
     *                                  ou diffère d'une jambe à l'autre
     */
    public static void logSummary(StrategyBook<?> book, DataContext context, long start, double amountPerDeal, double costRate) {
        measured(book, context, start, amountPerDeal, costRate).ifPresent(performance -> performance.log(book));
    }

    /**
     * Sharpe annualisé, frais déduits : le {@code sharpeAnnualized} de {@link #logSummary}, avec les mêmes arguments et
     * les mêmes exceptions. Sert de critère pour comparer des réglages.
     *
     * @return NaN s'il n'est pas défini : gains constants (aucun deal) ou moins de deux gains
     */
    public static double sharpe(StrategyBook<?> book, DataContext context, long start, double amountPerDeal, double costRate) {
        return measured(book, context, start, amountPerDeal, costRate).map(StrategyPerformance::sharpe).orElse(Double.NaN);
    }

    /** Vérifie les arguments et remplit les gains ; vide s'il y a trop peu de bougies. */
    private static Optional<StrategyPerformance> measured(StrategyBook<?> book, DataContext context, long start,
                                                          double amountPerDeal, double costRate) {
        Objects.requireNonNull(book, "book must not be null");
        Objects.requireNonNull(context, "context must not be null");
        if (!(amountPerDeal > 0) || Double.isInfinite(amountPerDeal) || !(costRate >= 0) || Double.isInfinite(costRate)) {
            log.error("{} invalidArgument reason=invalidAmountOrCost amountPerDeal={} costRate={}", LOG_TAG, amountPerDeal, costRate);
            throw new IllegalArgumentException("amountPerDeal must be strictly positive and costRate positive, both finite");
        }
        TimeFrame[] timeFrames = context.getTimeFrames();
        if (timeFrames.length != 1) {
            log.error("{} invalidArgument reason=singleTimeFrameRequired timeFrames={}", LOG_TAG, Arrays.toString(timeFrames));
            throw new IllegalArgumentException("the context must have exactly one time frame");
        }
        StrategyPerformance performance = new StrategyPerformance(context, timeFrames[0], start, amountPerDeal, costRate);
        if (performance.gains.length < MIN_GAINS) {
            log.warn("{} notEnoughCandles timeFrame={} gains={} required={}", LOG_TAG, timeFrames[0], performance.gains.length, MIN_GAINS);
            return Optional.empty();
        }
        performance.measure(book);
        return Optional.of(performance);
    }

    private double sharpe() {
        return AnnualizedSharpe.of(new ArrayVector(gains), measuredGrid());
    }

    /** Dates des gains, précédées de la clôture de base. */
    private TimeGrid measuredGrid() {
        return new SliceTimeGrid(grid, base, grid.size());
    }

    /**
     * Remplit le tableau des gains, date par date. Les positions encore ouvertes comptent aussi : sans elles, leurs
     * pertes en cours disparaîtraient.
     */
    private void measure(StrategyBook<?> book) {
        for (ClosePosition<?> deal : book.getClosePositions()) {
            checkCandles(deal.position(), deal.position().legs().stream().map(FilledLeg::entry).toList());
            checkCandles(deal.position(), deal.exits().values());
        }
        for (OpenPosition<?> position : book.getOpenPositions()) {
            checkCandles(position, position.legs().stream().map(FilledLeg::entry).toList());
        }
        for (int i = base + 1; i < grid.size(); i++) {
            for (ClosePosition<?> deal : book.getClosePositions()) {
                long exit = deal.exits().values().iterator().next().timestamp();
                if (grid.getTimeStamp(i) <= exit) {
                    addDay(deal.position(), i);
                }
                if (grid.getTimeStamp(i) == exit) {
                    addCost(deal.position(), i, i);
                }
            }
            for (OpenPosition<?> position : book.getOpenPositions()) {
                addDay(position, i);
            }
        }
    }

    /** Ajoute le gain de {@code position} entre les clôtures i − 1 et i, rien si elle n'est pas encore entrée à i − 1. */
    private void addDay(OpenPosition<?> position, int i) {
        long entry = position.legs().getFirst().entry().timestamp();
        if (grid.getTimeStamp(i) <= entry) {
            return;
        }
        openDeals[i - base - 1]++;
        for (FilledLeg leg : position.legs()) {
            double gain = quantity(position, leg) * (close(leg, i) - close(leg, i - 1));
            gains[i - base - 1] += leg.side() == Side.LONG ? gain : -gain;
        }
        if (grid.getTimeStamp(i - 1) == entry) {
            addCost(position, i - 1, i);
        }
    }

    /** Frais des ordres passés sur toutes les jambes à la clôture {@code order}, comptés dans le gain de la bougie {@code i}. */
    private void addCost(OpenPosition<?> position, int order, int i) {
        double cost = costRate * position.legs().stream().mapToDouble(leg -> quantity(position, leg) * close(leg, order)).sum();
        gains[i - base - 1] -= cost;
        totalCosts += cost;
    }

    /** Nombre d'actions de {@code leg} : le montant du deal qui lui revient, divisé par le prix d'une action à l'entrée. */
    private double quantity(OpenPosition<?> position, FilledLeg leg) {
        double amountOnLeg = amountPerDeal * position.entryShare(leg);
        return amountOnLeg / leg.entry().close();
    }

    private double close(FilledLeg leg, int i) {
        return context.getCandleTimeSerie(leg.instrument(), timeFrame).getValue(i);
    }

    /** Vérifie que les bougies d'un même ordre, une par jambe, ont une seule date et que la période mesurée la contient. */
    private void checkCandles(OpenPosition<?> position, Collection<Candle> candles) {
        long date = candles.iterator().next().timestamp();
        int index = grid.floorIndex(date);
        if (index < base || grid.getTimeStamp(index) != date || candles.stream().anyMatch(candle -> candle.timestamp() != date)) {
            log.error("{} invalidArgument reason=candleNotInPeriod position={} timeFrame={} candles={} firstCandle={}", LOG_TAG,
                    position.id(), timeFrame, candles, Instant.ofEpochSecond(grid.getTimeStamp(base)));
            throw new IllegalArgumentException("the legs of position " + position.id() + " must share one " + timeFrame
                    + " candle of the measured period, but " + Instant.ofEpochSecond(date) + " is missing or differs between legs");
        }
    }

    private void log(StrategyBook<?> book) {
        Vector gainVector = new ArrayVector(gains);
        Vector marketReturns = new SliceVector(MarketSummary.returns(context.getInstruments(), context, timeFrame), base, grid.size() - 1);
        double sharpe = sharpe();
        double sharpeError = AnnualizedSharpe.standardError(sharpe, measuredGrid());
        double totalGain = Arrays.stream(gains).sum();
        double maxDrawdown = maxDrawdown();
        double meanOpenDeals = Arrays.stream(openDeals).average().orElseThrow();
        double maxOpenDeals = Arrays.stream(openDeals).max().orElseThrow();
        double maxBudget = maxOpenDeals * amountPerDeal;
        Vector slices = new ArrayVector(IntStream.range(0, sliceCount()).mapToDouble(this::sliceGain).toArray());
        double meanSlice = DescriptiveStatistics.mean(slices);
        double stdSlice = Math.sqrt(DescriptiveStatistics.variance(slices));
        double tStat = meanSlice / (stdSlice / Math.sqrt(slices.size()));
        log.info("""
                        {} strategySummary
                          period     timeFrame={} firstCandle={} lastCandle={}
                          deals      closedDeals={} openDeals={} meanOpenDeals={} maxOpenDeals={} amountPerDeal={}
                          backtest   maxBudget={} totalGain={} totalGainPct={} totalCosts={} costRatePct={}
                          drawdown   maxDrawdown={} budgetPct={} gainPct={} peak={}
                          sharpe     sharpeAnnualized={} low={} high={} confidencePct=68% marketCorrelation={}
                          stability  verdict={} tStat={} meanGain={} stdGain={} positiveSlices={}/{}
                          gains      from {}
                                     gain {}""", LOG_TAG,
                timeFrame, Instant.ofEpochSecond(grid.getTimeStamp(base + 1)), Instant.ofEpochSecond(grid.getTimeStamp(grid.size() - 1)),
                book.getClosePositions().size(), book.getOpenPositions().size(), format("%.1f", meanOpenDeals), format("%.0f", maxOpenDeals), format("%.2f", amountPerDeal),
                format("%.2f", maxBudget), format("%+.2f", totalGain), formatPct("%+.2f", 100 * totalGain / maxBudget), format("%.2f", totalCosts), formatPct("%.3f", 100 * costRate),
                format("%.2f", maxDrawdown), formatPct("%.2f", 100 * maxDrawdown / maxBudget), totalGain > 0 ? formatPct("%.1f", 100 * maxDrawdown / totalGain) : "n/a", format("%.2f", peak()),
                format("%.3f", sharpe), format("%.3f", sharpe - sharpeError), format("%.3f", sharpe + sharpeError), format("%.3f", Correlation.of(gainVector, marketReturns)),
                verdict(tStat), format("%.2f", tStat), format("%+.2f", meanSlice), format("%.2f", stdSlice),
                IntStream.range(0, slices.size()).filter(slice -> slices.getValue(slice) > 0).count(), slices.size(),
                sliceStarts(), sliceGains());
    }

    /**
     * Le t compare le gain moyen des tranches à son erreur standard : moyenne / (écart-type / √tranches). Contrairement à
     * moyenne / écart-type, il ne dépend presque pas du nombre de tranches. Sous 1, le gain moyen ne se distingue pas du
     * hasard ou est négatif ; à partir de 2, il est improbable qu'il soit dû au hasard.
     */
    private static String verdict(double tStat) {
        if (Double.isNaN(tStat)) {
            return "n/a";
        }
        if (tStat < UNSTABLE_BELOW) {
            return "UNSTABLE";
        }
        return tStat < STABLE_FROM ? "UNCERTAIN" : "STABLE";
    }

    /** Date (UTC) de la première bougie de chaque tranche, une colonne par tranche. */
    private String sliceStarts() {
        return IntStream.range(0, sliceCount())
                .mapToObj(slice -> Instant.ofEpochSecond(grid.getTimeStamp(base + 1 + sliceStart(slice))).toString().substring(0, 10))
                .collect(Collectors.joining(" "));
    }

    /** Somme des gains par bougie de chaque tranche, alignée sous {@link #sliceStarts()}. */
    private String sliceGains() {
        return IntStream.range(0, sliceCount())
                .mapToObj(slice -> format("%+10.2f", sliceGain(slice)))
                .collect(Collectors.joining(" "));
    }

    private double sliceGain(int slice) {
        return Arrays.stream(gains, sliceStart(slice), sliceStart(slice + 1)).sum();
    }

    /** Une tranche a au moins une bougie. */
    private int sliceCount() {
        return Math.min(GAIN_SLICES, gains.length);
    }

    /** Indice dans {@code gains} du début de la tranche ; les tailles diffèrent d'une bougie au plus. */
    private int sliceStart(int slice) {
        return slice * gains.length / sliceCount();
    }

    /** Positive ou nulle. */
    private double maxDrawdown() {
        double cumulated = 0;
        double peak = 0;
        double drawdown = 0;
        for (double gain : gains) {
            cumulated += gain;
            peak = Math.max(peak, cumulated);
            drawdown = Math.max(drawdown, peak - cumulated);
        }
        return drawdown;
    }

    private double peak() {
        double cumulated = 0;
        double peak = 0;
        for (double gain : gains) {
            cumulated += gain;
            peak = Math.max(peak, cumulated);
        }
        return peak;
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }

    /** Avec le signe %, sauf pour NaN. */
    private static String formatPct(String pattern, double pct) {
        return Double.isNaN(pct) ? "NaN" : format(pattern, pct) + "%";
    }
}
