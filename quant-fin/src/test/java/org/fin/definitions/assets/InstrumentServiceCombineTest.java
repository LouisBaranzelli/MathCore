package org.fin.definitions.assets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link InstrumentService#combine} : paires distinctes, ordre déterministe par ticker. */
@DisplayName("Combinaison des instruments en paires")
class InstrumentServiceCombineTest {

    @Test
    @DisplayName("Produit les n(n−1)/2 paires, triées par ticker quel que soit l'ordre d'entrée")
    void shouldCombineSortedByTicker() {
        List<Map.Entry<Instrument, Instrument>> pairs = InstrumentService.combine(List.of(Stock.CS, Stock.AC, Stock.AI));

        assertEquals(List.of(
                Map.entry(Stock.AC, Stock.AI),
                Map.entry(Stock.AC, Stock.CS),
                Map.entry(Stock.AI, Stock.CS)), pairs);
    }

    @Test
    @DisplayName("Ignore les doublons")
    void shouldIgnoreDuplicates() {
        List<Map.Entry<Instrument, Instrument>> pairs = InstrumentService.combine(List.of(Stock.AI, Stock.AC, Stock.AI));

        assertEquals(List.of(Map.entry(Stock.AC, Stock.AI)), pairs);
    }

    @Test
    @DisplayName("Renvoie une liste vide avec moins de deux instruments distincts")
    void shouldReturnEmptyBelowTwoInstruments() {
        assertTrue(InstrumentService.combine(List.of(Stock.AC, Stock.AC)).isEmpty());
    }

    @Test
    @DisplayName("Rejette une liste nulle")
    void shouldRejectNull() {
        assertThrows(NullPointerException.class, () -> InstrumentService.combine(null));
    }
}
