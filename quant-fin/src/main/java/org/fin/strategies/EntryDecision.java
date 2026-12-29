package org.fin.strategies;

import java.util.List;

/**
 * Décision d'entrée émise par {@link StrategyRunner} : une intention, pas une position.
 * Le dimensionnement et l'exécution (broker ou simulateur de fills) sont à la charge du consommateur,
 * qui ouvre ensuite la position dans le {@link StrategyBook}.
 *
 * @param candidate candidat sur lequel entrer
 * @param direction sens de la relation ; les jambes s'en déduisent par {@link #legs()}
 * @param strength  force d'entrée, dans ]0, 1]
 * @param at        instant de la décision, epoch secondes
 */
public record EntryDecision<C extends Calibration>(Candidate<C> candidate, Side direction, double strength, long at) {

    /** Jambes à exécuter, avec leurs ratios de quantité. */
    public List<Leg> legs() {
        return candidate.getCalibration().legs(direction);
    }
}
