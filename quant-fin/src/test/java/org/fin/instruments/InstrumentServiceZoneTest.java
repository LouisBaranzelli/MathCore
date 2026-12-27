package org.fin.instruments;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link InstrumentService#findByFieldAndZone} et du rattachement des pays à leur {@link Zone}. */
@DisplayName("Recherche des instruments par domaine et zone")
class InstrumentServiceZoneTest {

    @ParameterizedTest(name = "{0} : {1}")
    @CsvSource({"FR, EUROPE", "GB, EUROPE", "CH, EUROPE", "US, AMERICA", "CA, AMERICA"})
    @DisplayName("Chaque pays appartient à sa zone, Royaume-Uni et Suisse compris")
    void shouldAttachCountryToZone(Country country, Zone zone) {
        assertEquals(zone, country.getZone());
    }

    @Test
    @DisplayName("Ne garde que le domaine demandé, dans tous les pays de la zone")
    void shouldFilterByFieldAndZone() {
        List<Instrument> banks = InstrumentService.findByFieldAndZone(Field.BANKS, Zone.EUROPE);

        assertTrue(banks.containsAll(List.of(Stock.BNP, Stock.GLE)));
        assertTrue(banks.stream().map(Stock.class::cast)
                .allMatch(stock -> stock.getField() == Field.BANKS && stock.getCountry().getZone() == Zone.EUROPE));
    }

    @Test
    @DisplayName("Les zones se partagent toutes les actions d'un domaine, sans perte ni doublon")
    void shouldPartitionFieldBetweenZones() {
        int europe = InstrumentService.findByFieldAndZone(Field.BANKS, Zone.EUROPE).size();
        int america = InstrumentService.findByFieldAndZone(Field.BANKS, Zone.AMERICA).size();

        assertEquals(InstrumentService.findByField(Field.BANKS).size(), europe + america);
    }

    @Test
    @DisplayName("Renvoie une liste vide si la zone n'a aucune action du domaine")
    void shouldReturnEmptyWithoutMatch() {
        assertTrue(InstrumentService.findByFieldAndZone(Field.ROAD_RAIL, Zone.EUROPE).isEmpty());
    }

    @Test
    @DisplayName("Rejette un domaine ou une zone nuls")
    void shouldRejectNull() {
        assertThrows(NullPointerException.class, () -> InstrumentService.findByFieldAndZone(null, Zone.EUROPE));
        assertThrows(NullPointerException.class, () -> InstrumentService.findByFieldAndZone(Field.BANKS, null));
    }
}
