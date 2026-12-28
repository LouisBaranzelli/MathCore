package org.fin.strategies;

import org.fin.chart.CandleChart;
import org.fin.context.DataContext;

import java.util.List;

/**
 * Cycle de vie d'une stratégie : sélection des candidats, validité, force d'entrée, pression de sortie.
 * Le dimensionnement des positions est hors du périmètre de la stratégie.
 */
public interface Strategy<C extends Calibration> {

    /** Sélectionne les candidats (relations exploitables) à l'instant courant de {@code history}. Pas de signal d'entrée. */
    List<Candidate<C>> screen(DataContext history);

    /** Vrai si la relation décrite par {@code calibration} tient toujours (pas de rupture structurelle). */
    boolean isStillValid(C calibration, DataContext history);

    /**
     * Sens de la relation à prendre à cet instant (ex. paire : LONG spread si z &lt; 0). Les instruments et leurs sens
     * s'en déduisent par {@link Calibration#legs}.
     */
    Side side(C calibration, DataContext history);

    /** Force d'entrée à cet instant, score de 0 à 1 (ex. dérivé du |z-score|). Pas une probabilité. */
    double strength(C calibration, DataContext history);

    /** Pression de sortie sur une position ouverte, score de 0 à 1 (1 = sortir). Pas une probabilité. */
    double sellPressure(OpenPosition<C> position, DataContext history);

    /**
     * Graphique qui explique un deal clôturé, du point de vue de la stratégie. Par défaut, un panneau de bougies par
     * jambe ({@link DealChart#perLeg}) ; à redéfinir pour montrer ce que la stratégie surveille (spread, indicateur).
     * <p>
     * Pour l'analyse après coup seulement : {@code context} contient les bougies postérieures à la sortie.
     *
     * @param deal    position clôturée par cette stratégie
     * @param context contexte qui contient les bougies d'entrée et de sortie du deal
     */
    default CandleChart getGraph(ClosePosition<C> deal, DataContext context) {
        return DealChart.perLeg(deal, context);
    }
}
