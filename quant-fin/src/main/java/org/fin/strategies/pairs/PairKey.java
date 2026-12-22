package org.fin.strategies.pairs;

import org.fin.instruments.Instrument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;

/**
 * Identité d'une paire : l'ensemble non ordonné de ses deux instruments, quels que soient α, β, la date, l'unité de
 * temps et le sens de la régression.
 * <ul>
 *   <li>Sens exclu : A/B et B/A portent le même risque, et une recalibration peut inverser l'orientation retenue
 *   (dependent, hedge). Le sens reste dans {@link PairTradingCalibration}.</li>
 *   <li>Unité de temps exclue : la même paire calibrée en D et en HR porte aussi le même risque. L'inclure
 *   permettrait d'ouvrir deux positions sur ce risque.</li>
 * </ul>
 * Conséquence : une seule position par paire. Les instruments sont rangés par ticker pour que {@code equals}
 * ne dépende pas de l'ordre. Les deux instruments sont non nuls et distincts.
 */
public record PairKey(Instrument first, Instrument second) {

    private static final Logger log = LoggerFactory.getLogger(PairKey.class);
    private static final String LOG_TAG = "[PAIR KEY]";
    private static final Comparator<Instrument> BY_TICKER = Comparator.comparing(Instrument::getTicker);

    public PairKey {
        if (first == null || second == null) {
            log.error("{} invalidArgument reason=nullInstrument", LOG_TAG);
            throw new NullPointerException("instruments must not be null");
        }
        if (first.equals(second)) {
            log.error("{} invalidArgument reason=identicalInstruments ticker={}", LOG_TAG, first.getTicker());
            throw new IllegalArgumentException("instruments must differ");
        }
        if (BY_TICKER.compare(first, second) > 0) {
            Instrument swap = first;
            first = second;
            second = swap;
        }
    }
}
