package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.instruments.Instrument;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * Jambe exécutée d'une position ouverte.
 *
 * @param quantity quantité exécutée, &gt; 0 et finie
 * @param entry    bougie d'exécution de l'entrée
 */
public record FilledLeg(Instrument instrument, Side side, double quantity, Candle entry) {

    private static final Logger log = LoggerFactory.getLogger(FilledLeg.class);
    private static final String LOG_TAG = "[FILLED LEG]";

    public FilledLeg {
        Objects.requireNonNull(instrument, "instrument must not be null");
        Objects.requireNonNull(side, "side must not be null");
        Objects.requireNonNull(entry, "entry must not be null");
        if (!(quantity > 0) || Double.isInfinite(quantity)) {
            log.error("{} invalidArgument reason=nonPositiveQuantity quantity={}", LOG_TAG, quantity);
            throw new IllegalArgumentException("quantity must be strictly positive and finite");
        }
    }
}
