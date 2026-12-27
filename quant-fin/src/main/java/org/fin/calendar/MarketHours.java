package org.fin.calendar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalTime;
import java.util.Objects;

/**
 * Séance de cotation en continu d'une bourse, en heure locale. Le fixing de clôture, qui suit la séance, n'y est pas : son
 * prix est la clôture de la bougie {@code D}. Les séances écourtées (veille de Noël par exemple) ne sont pas gérées.
 *
 * @param opening ouverture, et date de la première bougie intraday
 * @param closing fin de séance, exclue : une bougie ne peut pas y commencer
 */
public record MarketHours(LocalTime opening, LocalTime closing) {

    private static final Logger log = LoggerFactory.getLogger(MarketHours.class);
    private static final String LOG_TAG = "[MARKET HOURS]";

    /** Paris, Amsterdam, Bruxelles, Milan, Madrid et Francfort. Sert aussi aux instruments sans pays. */
    static final MarketHours CONTINENTAL_EUROPE = new MarketHours(LocalTime.of(9, 0), LocalTime.of(17, 30));
    /** Zurich : le fixing de clôture commence dix minutes plus tôt qu'ailleurs. */
    static final MarketHours SWITZERLAND = new MarketHours(LocalTime.of(9, 0), LocalTime.of(17, 20));
    static final MarketHours LONDON = new MarketHours(LocalTime.of(8, 0), LocalTime.of(16, 30));
    /** New York et Toronto. */
    static final MarketHours NORTH_AMERICA = new MarketHours(LocalTime.of(9, 30), LocalTime.of(16, 0));

    public MarketHours {
        Objects.requireNonNull(opening, "opening must not be null");
        Objects.requireNonNull(closing, "closing must not be null");
        if (!opening.isBefore(closing)) {
            log.error("{} invalidArgument reason=openingNotBeforeClosing opening={} closing={}", LOG_TAG, opening, closing);
            throw new IllegalArgumentException("opening must be before closing");
        }
    }

    /** Indique si une bougie peut commencer à {@code time}. */
    public boolean contains(LocalTime time) {
        return !time.isBefore(opening) && time.isBefore(closing);
    }
}
