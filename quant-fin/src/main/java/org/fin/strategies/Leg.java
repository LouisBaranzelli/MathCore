package org.fin.strategies;

import org.fin.instruments.Instrument;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * Jambe d'une relation à trader, avant dimensionnement : instrument, sens et poids relatif
 * (ex. paire : 1 sur dependent, |β| sur hedge). Le composant de dimensionnement en déduit les quantités.
 *
 * @param weight nombre d'actions relatif, &gt; 0 et fini, pas un montant : β = 2 signifie 2 actions hedge pour 1 action
 *               dependent (à devise égale). Le montant d'une jambe exécutée est quantité × prix, voir {@link OpenPosition#entryShare}
 */
public record Leg(Instrument instrument, Side side, double weight) {

    private static final Logger log = LoggerFactory.getLogger(Leg.class);
    private static final String LOG_TAG = "[LEG]";

    public Leg {
        Objects.requireNonNull(instrument, "instrument must not be null");
        Objects.requireNonNull(side, "side must not be null");
        if (!(weight > 0) || Double.isInfinite(weight)) {
            log.error("{} invalidArgument reason=nonPositiveWeight weight={}", LOG_TAG, weight);
            throw new IllegalArgumentException("weight must be strictly positive and finite");
        }
    }
}
