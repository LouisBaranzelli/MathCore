package org.fin.strategies;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Carnet d'une stratégie : candidats suivis et positions ouvertes, indexés par {@link Calibration#key()}.
 * Une relation est soit candidate, soit en position, jamais les deux. Non thread-safe.
 */
public final class StrategyBook<C extends Calibration> {

    private static final Logger log = LoggerFactory.getLogger(StrategyBook.class);
    private static final String LOG_TAG = "[STRATEGY BOOK]";

    private final Map<Object, Candidate<C>> candidates = new LinkedHashMap<>();
    private final Map<Object, OpenPosition<C>> openPositions = new LinkedHashMap<>();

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
        log.info("{} positionOpened key={} side={}", LOG_TAG, key, position.side());
    }

    /** Copie des candidats, dans l'ordre d'ajout. */
    public List<Candidate<C>> getCandidates() {
        return List.copyOf(candidates.values());
    }

    /** Copie des positions ouvertes, dans l'ordre d'ouverture. */
    public List<OpenPosition<C>> getOpenPositions() {
        return List.copyOf(openPositions.values());
    }
}
