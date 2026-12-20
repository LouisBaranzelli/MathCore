package org.fin.strategies;

import org.fin.instruments.Instrument;
import org.series.timeserie.TimeFrame;

/**
 * Candidat retenu par {@link Strategy#screen} : une relation exploitable à un instant donné.
 * Ce n'est pas encore un signal : le côté et le moment d'entrée sont décidés via {@link Strategy#strength}.
 */
public interface Candidate<C extends Calibration> {

    C getCalibration();

    /** Instant de sélection, en secondes epoch (même horloge que {@code DataContext}). */
    long at();

    Instrument getInstrument();

    /** Identité de la relation candidate, voir {@link Calibration#key()}. */
    default Object key() {
        return getCalibration().key();
    }

    /** Unité de temps de la calibration. */
    default TimeFrame timeFrame() {
        return getCalibration().timeFrame();
    }
}
