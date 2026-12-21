package org.fin.strategies;

import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;

/**
 * Position ouverte sur une relation, avec ses jambes exécutées et la calibration figée au screen.
 * Une stratégie à un seul instrument a une seule jambe.
 *
 * @param id          identifiant unique de la position
 * @param strategyId  identifiant de la stratégie qui l'a ouverte
 * @param direction   sens de la relation (ex. paire : LONG spread ou SHORT spread), voir {@link Strategy#side}
 * @param legs        jambes exécutées, au moins une
 * @param entryTime   instant d'entrée, en secondes epoch
 * @param calibration calibration de la relation
 */
public record OpenPosition<C extends Calibration>(String id,
                                                  String strategyId,
                                                  Side direction,
                                                  List<FilledLeg> legs,
                                                  long entryTime,
                                                  C calibration) {

    public OpenPosition {
        Objects.requireNonNull(direction, "direction must not be null");
        Objects.requireNonNull(calibration, "calibration must not be null");
        legs = List.copyOf(Objects.requireNonNull(legs, "legs must not be null"));
        if (legs.isEmpty()) {
            LoggerFactory.getLogger(OpenPosition.class).error("[OPEN POSITION] invalidArgument reason=noLeg");
            throw new IllegalArgumentException("a position needs at least one leg");
        }
    }
}
