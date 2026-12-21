package org.fin.strategies;

import org.fin.context.DataContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Exécute une stratégie sur un {@link StrategyBook} à l'instant courant d'un contexte.
 * {@link #screen} et {@link #execute} sont séparés : le screen est coûteux (un test par paire) et tourne à un rythme
 * choisi par l'appelant (ex. hebdomadaire), {@code execute} à chaque bougie. Pas de dimensionnement : il émet des décisions
 * vers un consommateur (backtest : simulateur de fills qui ouvre la position dans le carnet ; live : broker, notification).
 * <p>
 * Un pas, sorties d'abord :
 * <ol>
 *   <li>pour chaque position ouverte, émet une {@link ExitDecision} si la relation ne tient plus
 *       ({@link ExitReason#INVALIDATED}) ou si la pression de sortie atteint le seuil ({@link ExitReason#SELL_PRESSURE}) ;</li>
 *   <li>retire les candidats dont la relation ne tient plus ({@link Strategy#isStillValid}) ;</li>
 *   <li>émet une {@link EntryDecision} pour chaque candidat de force ≥ seuil.</li>
 * </ol>
 * Le carnet ne change qu'à l'exécution par les consommateurs ({@link StrategyBook#open}, {@link StrategyBook#close}) :
 * une décision non exécutée peut être réémise au pas suivant.
 */
public final class StrategyRunner<C extends Calibration> {

    private static final Logger log = LoggerFactory.getLogger(StrategyRunner.class);
    private static final String LOG_TAG = "[STRATEGY RUNNER]";

    private final Strategy<C> strategy;
    private final double entryThreshold;
    private final double exitThreshold;
    private final Consumer<EntryDecision<C>> onEntry;
    private final Consumer<ExitDecision<C>> onExit;

    /**
     * @param strategy       stratégie exécutée
     * @param entryThreshold force minimale d'entrée, dans ]0, 1] ; une force &gt; 0 est déjà un signal de la stratégie,
     *                       le seuil permet d'être plus exigeant
     * @param exitThreshold  pression de sortie minimale pour sortir, dans ]0, 1]
     * @param onEntry        consommateur des décisions d'entrée
     * @param onExit         consommateur des décisions de sortie
     */
    public StrategyRunner(Strategy<C> strategy, double entryThreshold, double exitThreshold,
                          Consumer<EntryDecision<C>> onEntry, Consumer<ExitDecision<C>> onExit) {
        if (strategy == null || onEntry == null || onExit == null) {
            log.error("{} invalidArgument reason=nullArgument", LOG_TAG);
            throw new NullPointerException("strategy, onEntry and onExit must not be null");
        }
        if (!(entryThreshold > 0 && entryThreshold <= 1)) {
            log.error("{} invalidArgument reason=thresholdOutOfRange entryThreshold={}", LOG_TAG, entryThreshold);
            throw new IllegalArgumentException("entryThreshold must be in ]0, 1]");
        }
        if (!(exitThreshold > 0 && exitThreshold <= 1)) {
            log.error("{} invalidArgument reason=thresholdOutOfRange exitThreshold={}", LOG_TAG, exitThreshold);
            throw new IllegalArgumentException("exitThreshold must be in ]0, 1]");
        }
        this.strategy = strategy;
        this.entryThreshold = entryThreshold;
        this.exitThreshold = exitThreshold;
        this.onEntry = onEntry;
        this.onExit = onExit;
    }

    /**
     * Ajoute au carnet les candidats du screen de la stratégie (voir {@link StrategyBook#addCandidate} : remplace un
     * candidat de même clé, ignore une relation déjà en position).
     *
     * @return nombre de candidats ajoutés ou remplacés
     */
    public int screen(StrategyBook<C> book, DataContext context) {
        return screen(book, context, candidate -> { });
    }

    /**
     * Comme {@link #screen(StrategyBook, DataContext)}, et notifie {@code onCandidate} pour chaque candidat ajouté
     * ou remplacé (ex. alerte « nouvelle paire »).
     */
    public int screen(StrategyBook<C> book, DataContext context, Consumer<Candidate<C>> onCandidate) {
        Objects.requireNonNull(book, "book must not be null");
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(onCandidate, "onCandidate must not be null");
        log.trace("{} screenStart at={}", LOG_TAG, context.getCurrentTimestamp());
        List<Candidate<C>> screened = strategy.screen(context);
        int added = 0;
        for (Candidate<C> candidate : screened) {
            if (book.addCandidate(candidate)) {
                onCandidate.accept(candidate);
                added++;
            }
        }
        log.info("{} screenCompleted screened={} added={}", LOG_TAG, screened.size(), added);
        return added;
    }

    /** Un pas de la stratégie à l'instant courant de {@code context}. */
    public void execute(StrategyBook<C> book, DataContext context) {
        Objects.requireNonNull(book, "book must not be null");
        Objects.requireNonNull(context, "context must not be null");
        log.trace("{} executeStart positions={} candidates={} at={}", LOG_TAG, book.getOpenPositions().size(),
                book.getCandidates().size(), context.getCurrentTimestamp());
        int exits = exits(book, context);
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
                Side direction = strategy.side(candidate.getCalibration(), context);
                onEntry.accept(new EntryDecision<>(candidate, direction, strength, context.getCurrentTimestamp()));
                entries++;
            }
        }
        log.debug("{} executeCompleted exits={} removed={} entries={}", LOG_TAG, exits, removed, entries);
    }

    private int exits(StrategyBook<C> book, DataContext context) {
        int exits = 0;
        long at = context.getCurrentTimestamp();
        for (OpenPosition<C> position : book.getOpenPositions()) {
            if (!strategy.isStillValid(position.calibration(), context)) {
                onExit.accept(new ExitDecision<>(position, ExitReason.INVALIDATED, Double.NaN, at));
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
}
