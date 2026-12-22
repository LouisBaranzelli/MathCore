package org.fin.strategies.pairs;

import org.fin.instruments.Instrument;

/**
 * Identité d'une paire : deux paires de mêmes jambes, dans le même ordre, sont la même relation quels que soient
 * α, β, la date et l'unité de temps de calibration.
 * <p>
 * L'unité de temps est volontairement exclue : la même paire calibrée en D et en HR porte le même risque (mêmes
 * instruments). L'inclure permettrait d'ouvrir deux positions sur ce risque. Conséquence : une seule position par
 * paire ; dans un même screen, l'unité de temps de plus haute fiabilité l'emporte.
 */
public record PairKey(Instrument dependent, Instrument hedge) {
}
