package org.fin.strategies;

import org.fin.context.DataContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Exécute une stratégie sur son {@link StrategyBook} (relation 1:1) à l'instant courant d'un contexte.
 * Immuable une fois construit, via {@link #builder}.
 * <p>
 * {@link #screen} et {@link #execute} sont séparés : le screen est coûteux (un test par paire) et tourne à un rythme
 * choisi par l'appelant (ex. hebdomadaire), {@code execute} à chaque bougie. Pas de dimensionnement : le runner émet des
 * décisions vers des consommateurs (backtest : simulateur de fills qui ouvre ou ferme la position dans le carnet ;
 * live : broker, notification).
 * <p>
 * Un pas d'{@code execute}, sorties d'abord :
 * <ol>
 *   <li>pour chaque position ouverte, émet une {@link ExitDecision} si la relation ne tient plus
 *       (motif : {@link ExitReason#of}) ou si la pression de sortie atteint le seuil ({@link ExitReason#SELL_PRESSURE}) ;</li>
 *   <li>retire les candidats dont la relation ne tient plus ({@link Strategy#validity}) ;</li>
 *   <li>émet une {@link EntryDecision} pour chaque candidat de force ≥ seuil.</li>
 * </ol>
 * Le carnet ne change qu'à l'exécution par les consommateurs ({@link StrategyBook#open}, {@link StrategyBook#close}) :
 * une décision non exécutée peut être réémise au pas suivant.
 */
public final class StrategyRunner<C extends Calibration> {

    private static final Logger log = LoggerFactory.getLogger(StrategyRunner.class);
    private static final String LOG_TAG = "[STRATEGY RUNNER]";

    /** Seuil d'entrée par défaut : tout signal de la stratégie (force &gt; 0). */
    public static final double DEFAULT_ENTRY_THRESHOLD = Double.MIN_VALUE;
    /** Seuil de sortie par défaut (paires : |z| ≤ 0,5 du côté de l'entrée, ou spread recroisé). */
    public static final double DEFAULT_EXIT_THRESHOLD = 0.75;

    private final Strategy<C> strategy;
    private final StrategyBook<C> book;
    private final double entryThreshold;
    private final double exitThreshold;
    private final Consumer<EntryDecision<C>> onEntry;
    private final Consumer<ExitDecision<C>> onExit;
    private final Consumer<Candidate<C>> onCandidate;

    private StrategyRunner(Builder<C> builder) {
        if (!(builder.entryThreshold > 0 && builder.entryThreshold <= 1)) {
            log.error("{} invalidArgument reason=thresholdOutOfRange entryThreshold={}", LOG_TAG, builder.entryThreshold);
            throw new IllegalArgumentException("entryThreshold must be in ]0, 1]");
        }
        if (!(builder.exitThreshold > 0 && builder.exitThreshold <= 1)) {
            log.error("{} invalidArgument reason=thresholdOutOfRange exitThreshold={}", LOG_TAG, builder.exitThreshold);
            throw new IllegalArgumentException("exitThreshold must be in ]0, 1]");
        }
        this.strategy = builder.strategy;
        this.book = builder.book;
        this.entryThreshold = builder.entryThreshold;
        this.exitThreshold = builder.exitThreshold;
        this.onEntry = builder.onEntry;
        this.onExit = builder.onExit;
        this.onCandidate = builder.onCandidate;
    }

    /**
     * @param strategy stratégie exécutée
     * @param book     carnet de cette stratégie
     */
    public static <C extends Calibration> Builder<C> builder(Strategy<C> strategy, StrategyBook<C> book) {
        return new Builder<>(strategy, book);
    }

    /** Carnet de la stratégie. */
    public StrategyBook<C> book() {
        return book;
    }

    /**
     * Ajoute au carnet les candidats du screen de la stratégie (voir {@link StrategyBook#addCandidate} : remplace un
     * candidat de même clé, ignore une relation déjà en position) et notifie {@code onCandidate} pour chacun.
     *
     * @return nombre de candidats ajoutés ou remplacés
     */
    public int screen(DataContext context) {
        Objects.requireNonNull(context, "context must not be null");
        log.trace("{} screenStart at={}", LOG_TAG, context.getCurrentTimestamp());
        List<Candidate<C>> screened = strategy.screen(context);
        int added = 0;
        for (Candidate<C> candidate : screened) {
            if (book.addCandidate(candidate)) {
                onCandidate.accept(candidate);
                added++;
            }
        }
        log.debug("{} screenCompleted screened={} added={}", LOG_TAG, screened.size(), added);
        return added;
    }

    /** Un pas de la stratégie à l'instant courant de {@code context}. */
    public void execute(DataContext context) {
        Objects.requireNonNull(context, "context must not be null");
        log.trace("{} executeStart positions={} candidates={} at={}", LOG_TAG, book.getOpenPositions().size(),
                book.getCandidates().size(), context.getCurrentTimestamp());
        int exits = exits(context);
        int removed = 0;
        int entries = 0;
        for (Candidate<C> candidate : book.getCandidates()) {
            Validity validity = strategy.validity(candidate.getCalibration(), context);
            if (!validity.isValid()) {
                book.removeCandidate(candidate);
                log.debug("{} candidateRemoved key={} reason={}", LOG_TAG, candidate.key(), validity);
                removed++;
                continue;
            }
            double strength = strategy.strength(candidate.getCalibration(), context);
            if (strength >= entryThreshold) {
                Side direction = strategy.side(candidate.getCalibration(), context);
                onEntry.accept(new EntryDecision<>(candidate, direction, strength, context.getCurrentTimestamp()));
                entries++;
            }
        }
        log.debug("{} executeCompleted exits={} removed={} entries={}", LOG_TAG, exits, removed, entries);
    }

    private int exits(DataContext context) {
        int exits = 0;
        long at = context.getCurrentTimestamp();
        for (OpenPosition<C> position : book.getOpenPositions()) {
            Validity validity = strategy.validity(position.calibration(), context);
            if (!validity.isValid()) {
                onExit.accept(new ExitDecision<>(position, ExitReason.of(validity), Double.NaN, at));
                exits++;
                continue;
            }
            double pressure = strategy.sellPressure(position, context);
            if (pressure >= exitThreshold) {
                onExit.accept(new ExitDecision<>(position, ExitReason.SELL_PRESSURE, pressure, at));
                exits++;
            }
        }
        return exits;
    }

    /** Construction d'un {@link StrategyRunner} : consommateurs sans effet et seuils par défaut si non fournis. */
    public static final class Builder<C extends Calibration> {

        private final Strategy<C> strategy;
        private final StrategyBook<C> book;
        private double entryThreshold = DEFAULT_ENTRY_THRESHOLD;
        private double exitThreshold = DEFAULT_EXIT_THRESHOLD;
        private Consumer<EntryDecision<C>> onEntry = decision -> { };
        private Consumer<ExitDecision<C>> onExit = decision -> { };
        private Consumer<Candidate<C>> onCandidate = candidate -> { };

        private Builder(Strategy<C> strategy, StrategyBook<C> book) {
            if (strategy == null || book == null) {
                log.error("{} invalidArgument reason=nullArgument", LOG_TAG);
                throw new NullPointerException("strategy and book must not be null");
            }
            this.strategy = strategy;
            this.book = book;
        }

        /** Force minimale d'entrée, dans ]0, 1] ; le seuil permet d'être plus exigeant que la stratégie. */
        public Builder<C> entryThreshold(double entryThreshold) {
            this.entryThreshold = entryThreshold;
            return this;
        }

        /** Pression de sortie minimale pour sortir, dans ]0, 1]. */
        public Builder<C> exitThreshold(double exitThreshold) {
            this.exitThreshold = exitThreshold;
            return this;
        }

        /** Consommateur des décisions d'entrée. */
        public Builder<C> onEntry(Consumer<EntryDecision<C>> onEntry) {
            this.onEntry = Objects.requireNonNull(onEntry, "onEntry must not be null");
            return this;
        }

        /** Consommateur des décisions de sortie. */
        public Builder<C> onExit(Consumer<ExitDecision<C>> onExit) {
            this.onExit = Objects.requireNonNull(onExit, "onExit must not be null");
            return this;
        }

        /** Consommateur notifié de chaque candidat ajouté par {@link StrategyRunner#screen}. */
        public Builder<C> onCandidate(Consumer<Candidate<C>> onCandidate) {
            this.onCandidate = Objects.requireNonNull(onCandidate, "onCandidate must not be null");
            return this;
        }

        public StrategyRunner<C> build() {
            return new StrategyRunner<>(this);
        }
    }
}
