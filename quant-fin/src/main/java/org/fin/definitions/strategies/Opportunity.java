package org.fin.definitions.strategies;

import org.fin.definitions.assets.Instrument;

import java.time.ZonedDateTime;

public interface Opportunity<C extends Calibration> {

    C getCalibration();

    /** Fiabilité de la relation, de 0 à 1 (plus haut = plus fiable).
     * Score de classement, pas une probabilité. */

    double getReliability();

    ZonedDateTime at();

    Instrument getInstrument();
}
