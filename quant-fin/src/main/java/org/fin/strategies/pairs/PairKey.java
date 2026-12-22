package org.fin.strategies.pairs;

import org.fin.instruments.Instrument;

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
 * ne dépende pas de l'ordre.
 */
public record PairKey(Instrument first, Instrument second) {

    private static final Comparator<Instrument> BY_TICKER = Comparator.comparing(Instrument::getTicker);

    public PairKey {
        if (BY_TICKER.compare(first, second) > 0) {
            Instrument swap = first;
            first = second;
            second = swap;
        }
    }
}
