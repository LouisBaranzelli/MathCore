package org.fin.strategies.pairs;

import org.fin.instruments.Instrument;
import org.series.timeserie.TimeFrame;

/**
 * Identité d'une paire : deux paires de mêmes jambes, dans le même ordre et sur la même unité de temps,
 * sont la même relation quels que soient α, β et la date de calibration.
 */
public record PairKey(Instrument dependent, Instrument hedge, TimeFrame timeFrame) {
}
