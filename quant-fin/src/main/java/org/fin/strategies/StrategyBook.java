package org.fin.strategies;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Carnet d'une stratégie : candidats suivis et positions ouvertes, indexés par {@link Calibration#key()}, et
 * historique des positions clôturées. Une relation est soit candidate, soit en position, jamais les deux ; elle peut
 * figurer plusieurs fois dans l'historique. Non thread-safe.
 */
public final class StrategyBook<C extends Calibration> {

    private static final Logger log = LoggerFactory.getLogger(StrategyBook.class);
    private static final String LOG_TAG = "[STRATEGY BOOK]";

    private final Map<Object, Candidate<C>> candidates = new LinkedHashMap<>();
    private final Map<Object, OpenPosition<C>> openPositions = new LinkedHashMap<>();
    private final List<ClosePosition<C>> closePositions = new ArrayList<>();

    /** Carnet vide. */
    public StrategyBook() {
    }

    /**
     * Carnet initialisé, par exemple à la reprise d'un live ou d'un backtest. Les positions sont ouvertes d'abord,
     * avec les mêmes règles que {@link #open} et {@link #addCandidate} : un candidat sur une relation déjà en
     * position est ignoré, deux positions sur la même relation sont refusées.
     *
     * @throws IllegalStateException si deux positions portent sur la même relation
     */
    public StrategyBook(List<OpenPosition<C>> openPositions, List<Candidate<C>> candidates) {
        Objects.requireNonNull(openPositions, "openPositions must not be null");
        Objects.requireNonNull(candidates, "candidates must not be null");
        openPositions.forEach(this::open);
        candidates.forEach(this::addCandidate);
    }

    /**
     * Ajoute un candidat, ou remplace celui de même clé (calibration plus récente).
     *
     * @return faux si une position est déjà ouverte sur cette relation : le candidat est ignoré
     */
    public boolean addCandidate(Candidate<C> candidate) {
        Objects.requireNonNull(candidate, "candidate must not be null");
        Object key = candidate.key();
        if (openPositions.containsKey(key)) {
            log.debug("{} candidateIgnored reason=positionAlreadyOpen key={}", LOG_TAG, key);
            return false;
        }
        candidates.put(key, candidate);
        return true;
    }

    /** Retire le candidat de même clé, s'il existe. */
    public void removeCandidate(Candidate<C> candidate) {
        Objects.requireNonNull(candidate, "candidate must not be null");
        candidates.remove(candidate.key());
    }

    /**
     * Enregistre une position exécutée et retire le candidat correspondant.
     *
     * @throws IllegalStateException si une position est déjà ouverte sur cette relation
     */
    public void open(OpenPosition<C> position) {
        Objects.requireNonNull(position, "position must not be null");
        Object key = position.calibration().key();
        if (openPositions.containsKey(key)) {
            log.error("{} positionAlreadyOpen key={}", LOG_TAG, key);
            throw new IllegalStateException("a position is already open on " + key);
        }
        candidates.remove(key);
        openPositions.put(key, position);
        log.info("{} positionOpened key={} direction={}", LOG_TAG, key, position.direction());
    }

    /**
     * Retire une position des positions ouvertes et ajoute sa clôture à l'historique.
     *
     * @throws IllegalStateException si {@code closed.position()} n'est pas la position ouverte sur cette relation
     */
    public void close(ClosePosition<C> closed) {
        Objects.requireNonNull(closed, "closed must not be null");
        Object key = closed.position().calibration().key();
        if (!closed.position().equals(openPositions.get(key))) {
            log.error("{} positionNotOpen key={} id={}", LOG_TAG, key, closed.position().id());
            throw new IllegalStateException("this position is not open on " + key);
        }
        openPositions.remove(key);
        closePositions.add(closed);
        if (closed.reason() != ExitReason.SELL_PRESSURE){
            removeCandidate(closed.position().candidate());
            log.info("{} candidate removed key={} reason={}", LOG_TAG, key, closed.reason());
        }
        log.info("{} positionClosed key={} reason={}", LOG_TAG, key, closed.reason());
    }

    /** Copie des candidats, dans l'ordre d'ajout. */
    public List<Candidate<C>> getCandidates() {
        return List.copyOf(candidates.values());
    }

    /** Copie des positions ouvertes, dans l'ordre d'ouverture. */
    public List<OpenPosition<C>> getOpenPositions() {
        return List.copyOf(openPositions.values());
    }

    /** Copie des positions clôturées, dans l'ordre de clôture. */
    public List<ClosePosition<C>> getClosePositions() {
        return List.copyOf(closePositions);
    }
}
