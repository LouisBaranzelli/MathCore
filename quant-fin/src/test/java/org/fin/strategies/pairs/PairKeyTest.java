package org.fin.strategies.pairs;

import org.fin.instruments.Stock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests de {@link PairKey} : clé non ordonnée, instruments non nuls et distincts. */
@DisplayName("Clé d'une paire")
class PairKeyTest {

    @Test
    @DisplayName("Ne dépend pas de l'ordre des instruments")
    void shouldBeUnordered() {
        assertEquals(new PairKey(Stock.AI, Stock.TTE), new PairKey(Stock.TTE, Stock.AI));
    }

    @Test
    @DisplayName("Range les instruments par ticker")
    void shouldSortByTicker() {
        PairKey key = new PairKey(Stock.TTE, Stock.AI);

        assertEquals(Stock.AI, key.first());
        assertEquals(Stock.TTE, key.second());
    }

    @Test
    @DisplayName("Rejette un premier instrument nul")
    void shouldRejectNullFirst() {
        assertThrows(NullPointerException.class, () -> new PairKey(null, Stock.AI));
    }

    @Test
    @DisplayName("Rejette un second instrument nul")
    void shouldRejectNullSecond() {
        assertThrows(NullPointerException.class, () -> new PairKey(Stock.AI, null));
    }

    @Test
    @DisplayName("Rejette deux fois le même instrument")
    void shouldRejectIdenticalInstruments() {
        assertThrows(IllegalArgumentException.class, () -> new PairKey(Stock.AI, Stock.AI));
    }
}
