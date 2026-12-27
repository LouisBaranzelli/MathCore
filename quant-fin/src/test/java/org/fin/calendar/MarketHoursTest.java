package org.fin.calendar;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Bornes d'une séance : l'ouverture est incluse, la clôture exclue. */
@DisplayName("Horaires d'une bourse")
class MarketHoursTest {

    private static final LocalTime OPENING = LocalTime.of(9, 30);
    private static final LocalTime CLOSING = LocalTime.of(16, 0);

    @ParameterizedTest(name = "{0} : en séance = {1}")
    @CsvSource({"09:29:59, false", "09:30:00, true", "15:59:59, true", "16:00:00, false"})
    @DisplayName("Une bougie peut commencer de l'ouverture incluse à la clôture exclue")
    void shouldIncludeOpeningOnly(LocalTime time, boolean expected) {
        assertEquals(expected, new MarketHours(OPENING, CLOSING).contains(time));
    }

    // Une séance qui passe minuit n'est pas gérée.
    @Test
    @DisplayName("Une clôture égale ou antérieure à l'ouverture est refusée")
    void shouldRejectClosingNotAfterOpening() {
        assertThrows(IllegalArgumentException.class, () -> new MarketHours(CLOSING, OPENING));
        assertThrows(IllegalArgumentException.class, () -> new MarketHours(OPENING, OPENING));
    }

    @Test
    @DisplayName("Une heure nulle est refusée")
    void shouldRejectNull() {
        assertThrows(NullPointerException.class, () -> new MarketHours(null, CLOSING));
        assertThrows(NullPointerException.class, () -> new MarketHours(OPENING, null));
    }
}
