package org.fin.strategies;

/**
 * Décision de sortie émise par {@link StrategyRunner} : une intention, pas une clôture.
 * Le consommateur exécute la sortie puis ferme la position dans le {@link StrategyBook}.
 *
 * @param position     position à fermer
 * @param reason       motif de la sortie
 * @param sellPressure pression de sortie, dans [0, 1] (non évaluée, donc NaN, si la relation est invalidée)
 * @param at           instant de la décision, epoch secondes
 */
public record ExitDecision<C extends Calibration>(OpenPosition<C> position, ExitReason reason, double sellPressure, long at) {
}
