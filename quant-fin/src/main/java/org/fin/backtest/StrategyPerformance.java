package org.fin.backtest;

import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.CandleTimeGrid;
import org.fin.context.DataContext;
import org.fin.indicators.AnnualizedSharpe;
import org.fin.indicators.MarketSummary;
import org.fin.instruments.Instrument;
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

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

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
     * Logge, frais déduits et dans l'unité de {@code amountPerDeal} :
     * <ul>
     * <li>gain total et frais totaux ;</li>
     * <li>Sharpe annualisé des gains par bougie (voir {@link AnnualizedSharpe}), les bougies sans deal comptant pour 0 ;</li>
     * <li>perte maximale : plus forte baisse du gain cumulé depuis son plus haut, 0 au départ ;</li>
     * <li>corrélation des gains avec les rendements du marché, moyenne des instruments du contexte comme dans
     * {@link MarketSummary} ; NaN si l'une des deux séries est constante ;</li>
     * <li>nombre moyen et maximal de deals ouverts ensemble ;</li>
     * <li>capital de référence, fixe sur toute la période : nombre maximal de deals ouverts ensemble ×
     * {@code amountPerDeal}, sans réinvestir les gains. Il n'est connu qu'après coup et ne sert qu'à exprimer en % le
     * gain total (croissance) et la perte maximale, NaN sans deal. Il est sans effet sur le Sharpe.</li>
     * </ul>
     * {@code amountPerDeal} est réparti entre les jambes selon {@link OpenPosition#entryShare}, comme dans
     * {@link ClosePosition#dealReturn()}. Les quantités restent fixes jusqu'à la sortie ; la variation du taux de change
     * pendant le deal est ignorée.
     * <p>
     * Les frais d'entrée comptent à la première bougie portée, ceux de sortie à la bougie de sortie. Un deal encore
     * ouvert est valorisé à la dernière clôture, sans frais de sortie.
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
            return;
        }
        // Les positions encore ouvertes comptent aussi : sans elles, leurs pertes en cours disparaîtraient.
        performance.measure(Stream.concat(
                book.getClosePositions().stream().map(closed -> performance.deal(closed.position(), closed.exits())),
                book.getOpenPositions().stream().map(position -> performance.deal(position, Map.of()))).toList());
        performance.log(book);
    }

    /** Remplit le tableau des gains : à chaque date, la somme des gains du jour des deals ouverts, moins les frais du jour. */
    private void measure(List<Deal> deals) {
        for (int i = base + 1; i < grid.size(); i++) {
            int date = i;
            List<Deal> open = deals.stream().filter(deal -> deal.isOpenAt(date)).toList();
            double cost = deals.stream().mapToDouble(deal -> deal.costAt(date)).sum();
            openDeals[i - base - 1] = open.size();
            gains[i - base - 1] = open.stream().mapToDouble(deal -> deal.gainAt(date)).sum() - cost;
            totalCosts += cost;
        }
    }

    /** @param exits bougies de sortie par instrument, vide si la position est encore ouverte */
    private Deal deal(OpenPosition<?> position, Map<Instrument, Candle> exits) {
        int last = grid.size() - 1;
        int entry = indexOf(position, position.legs().stream().map(FilledLeg::entry).toList());
        int exit = exits.isEmpty() ? last : indexOf(position, exits.values());
        List<DealLeg> legs = position.legs().stream().map(leg -> dealLeg(position, leg, exits.get(leg.instrument()))).toList();
        double exitAmount = exits.isEmpty() ? 0 : legs.stream().mapToDouble(leg -> Math.abs(leg.signedQuantity()) * leg.exitPrice()).sum();
        // Les bornes ramènent dans la période mesurée les frais d'un ordre passé sur sa première ou sa dernière bougie.
        return new Deal(legs, entry, exit, Math.min(entry + 1, last), costRate * amountPerDeal,
                Math.max(exit, base + 1), costRate * exitAmount);
    }

    /** @param exit bougie de sortie, null si la position est encore ouverte : la dernière clôture en tient lieu */
    private DealLeg dealLeg(OpenPosition<?> position, FilledLeg leg, Candle exit) {
        CandleTimeSerie serie = context.getCandleTimeSerie(leg.instrument(), timeFrame);
        double entryPrice = leg.entry().close();
        double quantity = amountPerDeal * position.entryShare(leg) / entryPrice;
        return new DealLeg(serie, leg.side() == Side.LONG ? quantity : -quantity, entryPrice,
                exit == null ? serie.getValue(grid.size() - 1) : exit.close());
    }

    /**
     * Index exact dans la grille des bougies d'un même ordre, une par jambe : une date absente est une erreur, jamais
     * remplacée par une voisine.
     */
    private int indexOf(OpenPosition<?> position, Collection<Candle> candles) {
        long timestamp = candles.iterator().next().timestamp();
        if (candles.stream().anyMatch(candle -> candle.timestamp() != timestamp)) {
            log.error("{} invalidArgument reason=legsOnDifferentCandles position={} candles={}", LOG_TAG, position.id(), candles);
            throw new IllegalArgumentException("the legs of position " + position.id() + " are not executed on the same candle");
        }
        int index = grid.floorIndex(timestamp);
        if (index < base || grid.getTimeStamp(index) != timestamp) {
            Instant date = Instant.ofEpochSecond(timestamp);
            log.error("{} invalidArgument reason=candleNotInPeriod position={} timeFrame={} candle={} firstCandle={}", LOG_TAG,
                    position.id(), timeFrame, date, Instant.ofEpochSecond(grid.getTimeStamp(base)));
            throw new IllegalArgumentException("the " + timeFrame + " candle " + date + " of position " + position.id()
                    + " is missing from the measured period of the context");
        }
        return index;
    }

    private void log(StrategyBook<?> book) {
        Vector gainVector = new ArrayVector(gains);
        Vector marketReturns = new SliceVector(MarketSummary.returns(context.getInstruments(), context, timeFrame), base, grid.size() - 1);
        double sharpe = AnnualizedSharpe.of(gainVector, new SliceTimeGrid(grid, base, grid.size()));
        log.info("{} strategySummary timeFrame={} firstCandle={} lastCandle={} closedDeals={} openDeals={} amountPerDeal={} costRatePct={} totalGain={} totalCosts={} sharpeAnnualized={} maxDrawdown={} marketCorrelation={}", LOG_TAG,
                timeFrame, Instant.ofEpochSecond(grid.getTimeStamp(base + 1)), Instant.ofEpochSecond(grid.getTimeStamp(grid.size() - 1)),
                book.getClosePositions().size(), book.getOpenPositions().size(), format("%.2f", amountPerDeal), format("%.3f", 100 * costRate),
                format("%+.2f", Arrays.stream(gains).sum()), format("%.2f", totalCosts), format("%.3f", sharpe),
                format("%.2f", maxDrawdown()), format("%.3f", Correlation.of(gainVector, marketReturns)));
        double maxOpenDeals = Arrays.stream(openDeals).max().orElseThrow();
        double capital = maxOpenDeals * amountPerDeal;
        log.info("{} exposure meanOpenDeals={} maxOpenDeals={} capital={} growthPct={} maxDrawdownPct={}", LOG_TAG,
                format("%.1f", Arrays.stream(openDeals).average().orElseThrow()), format("%.0f", maxOpenDeals), format("%.2f", capital),
                format("%+.2f", 100 * Arrays.stream(gains).sum() / capital), format("%.2f", 100 * maxDrawdown() / capital));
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

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }

    /**
     * Deal placé sur la grille. {@code entry} et {@code exit} sont les index des bougies d'exécution, {@code exit} étant
     * la dernière bougie si le deal est encore ouvert.
     *
     * @param entryCostIndex bougie où comptent les frais d'entrée
     * @param exitCostIndex  bougie où comptent les frais de sortie
     */
    private record Deal(List<DealLeg> legs, int entry, int exit, int entryCostIndex, double entryCost, int exitCostIndex, double exitCost) {

        /** Entré à la clôture de {@code entry}, le deal gagne ou perd à partir de la bougie suivante, sortie comprise. */
        private boolean isOpenAt(int index) {
            return entry < index && index <= exit;
        }

        /** Gain hors frais entre la clôture précédente et celle de {@code index}. */
        private double gainAt(int index) {
            return legs.stream().mapToDouble(leg -> leg.signedQuantity() * (priceAt(leg, index) - priceAt(leg, index - 1))).sum();
        }

        private double priceAt(DealLeg leg, int index) {
            if (index == entry) {
                return leg.entryPrice();
            }
            return index == exit ? leg.exitPrice() : leg.serie().getValue(index);
        }

        private double costAt(int index) {
            return (index == entryCostIndex ? entryCost : 0) + (index == exitCostIndex ? exitCost : 0);
        }
    }

    /** @param signedQuantity nombre d'actions, négatif si la jambe est vendue */
    private record DealLeg(CandleTimeSerie serie, double signedQuantity, double entryPrice, double exitPrice) {
    }
}
