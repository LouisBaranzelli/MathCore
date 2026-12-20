package org.fin.strategies;

/**
 * Décision d'entrée émise par {@link StrategyRunner} : une intention, pas une position.
 * Le dimensionnement et l'exécution (broker ou simulateur de fills) sont à la charge du consommateur,
 * qui ouvre ensuite la position dans le {@link StrategyBook}.
 *
 * @param candidate candidat sur lequel entrer
 * @param side      sens sur l'instrument du candidat
 * @param strength  force d'entrée, dans ]0, 1]
 * @param at        instant de la décision, epoch secondes
 */
public record EntryDecision<C extends Calibration>(Candidate<C> candidate, Side side, double strength, long at) {
}
