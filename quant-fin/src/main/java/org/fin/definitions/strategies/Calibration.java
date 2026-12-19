package org.fin.definitions.strategies;

import org.fin.definitions.assets.Instrument;
import org.series.timeserie.TimeFrame;

/**
 * Relation estimée par une stratégie (ex. jambes et bêta d'un spread).
 * Figée à l'entrée en position.
 */
public interface Calibration {

    /** Fiabilité de la relation, score de 0 à 1 (plus haut = plus fiable). Pas une probabilité. */
    double reliability();


}
