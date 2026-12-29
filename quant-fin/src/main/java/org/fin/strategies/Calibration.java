package org.fin.strategies;

import java.util.List;

import org.series.timeserie.TimeFrame;

/**
 * Relation estimée par une stratégie (ex. jambes et bêta d'un spread).
 * Figée à l'entrée en position.
 */
public interface Calibration {

    /** Fiabilité de la relation, score de 0 à 1 (plus haut = plus fiable). Pas une probabilité. */
    double reliability();

    /** Unité de temps des bougies sur lesquelles la relation a été estimée ; ses paramètres n'ont de sens que sur elle. */
    TimeFrame timeFrame();

    /**
     * Identité de la relation, indépendante de ses paramètres estimés : deux calibrations de même clé
     * (au sens de {@code equals}) décrivent la même relation, recalibrée ou non. Sert de clé dans {@link StrategyBook}.
     */
    Object key();

    /**
     * Jambes à traiter pour prendre la relation dans le sens {@code direction}, avec leurs ratios de quantité.
     * Ex. paire, LONG spread : +1 dependent et −β hedge.
     */
    List<Leg> legs(Side direction);
}
