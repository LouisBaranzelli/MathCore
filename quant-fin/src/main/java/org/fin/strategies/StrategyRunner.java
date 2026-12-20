package org.fin.strategies;

import org.fin.context.DataContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Exécute une stratégie sur un {@link StrategyBook} à l'instant courant d'un contexte.
 * Ne fait ni screen (responsabilité de l'appelant, coûteux) ni dimensionnement : il émet des décisions
 * vers un consommateur (backtest : simulateur de fills qui ouvre la position dans le carnet ; live : broker, notification).
 * <p>
 * Un pas : 1. retire les candidats dont la relation ne tient plus ({@link Strategy#isStillValid}) ;
 * 2. émet une {@link EntryDecision} pour chaque candidat de force ≥ seuil. Tant que le consommateur n'a pas ouvert
 * la position, le candidat reste dans le carnet et peut être réémis au pas suivant. Les sorties viendront ensuite.
 */
public final class StrategyRunner<C extends Calibration> {

    private static final Logger log = LoggerFactory.getLogger(StrategyRunner.class);
    private static final String LOG_TAG = "[STRATEGY RUNNER]";

    private final Strategy<C> strategy;
    private final double entryThreshold;
    private final Consumer<EntryDecision<C>> onEntry;

    /**
     * @param strategy       stratégie exécutée
     * @param entryThreshold force minimale d'entrée, dans ]0, 1] ; une force &gt; 0 est déjà un signal de la stratégie,
     *                       le seuil permet d'être plus exigeant
     * @param onEntry        consommateur des décisions d'entrée
     */
    public StrategyRunner(Strategy<C> strategy, double entryThreshold, Consumer<EntryDecision<C>> onEntry) {
        if (strategy == null || onEntry == null) {
            log.error("{} invalidArgument reason=nullArgument", LOG_TAG);
            throw new NullPointerException("strategy and onEntry must not be null");
        }
        if (!(entryThreshold > 0 && entryThreshold <= 1)) {
            log.error("{} invalidArgument reason=thresholdOutOfRange entryThreshold={}", LOG_TAG, entryThreshold);
            throw new IllegalArgumentException("entryThreshold must be in ]0, 1]");
        }
        this.strategy = strategy;
        this.entryThreshold = entryThreshold;
        this.onEntry = onEntry;
    }

    /** Un pas de la stratégie à l'instant courant de {@code context}. */
    public void execute(StrategyBook<C> book, DataContext context) {
        Objects.requireNonNull(book, "book must not be null");
        Objects.requireNonNull(context, "context must not be null");
        log.trace("{} executeStart candidates={} at={}", LOG_TAG, book.getCandidates().size(), context.getCurrentTimestamp());
        int removed = 0;
        int entries = 0;
        for (Candidate<C> candidate : book.getCandidates()) {
            if (!strategy.isStillValid(candidate.getCalibration(), context)) {
                book.removeCandidate(candidate);
                removed++;
                continue;
            }
            double strength = strategy.strength(candidate.getCalibration(), context);
            if (strength >= entryThreshold) {
                Side side = strategy.side(candidate.getCalibration(), context);
                onEntry.accept(new EntryDecision<>(candidate, side, strength, context.getCurrentTimestamp()));
                entries++;
            }
        }
        log.debug("{} executeCompleted removed={} entries={}", LOG_TAG, removed, entries);
    }
}
