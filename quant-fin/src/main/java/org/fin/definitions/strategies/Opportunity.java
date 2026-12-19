package org.fin.definitions.strategies;

import org.fin.definitions.assets.Instrument;
import org.series.timeserie.TimeFrame;

/** Opportunité détectée par une stratégie à un instant donné. */
public interface Opportunity<C extends Calibration> {

    C getCalibration();

    Side getSide();

    /** Instant de détection, en millisecondes epoch (même horloge que {@code DataContext}). */
    long at();

    Instrument getInstrument();

    TimeFrame timeFrame();
}
