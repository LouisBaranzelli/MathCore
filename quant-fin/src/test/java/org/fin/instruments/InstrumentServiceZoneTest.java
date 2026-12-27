package org.fin.instruments;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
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

    /** Sur tous les domaines : une double cotation ajoutée plus tard dans {@link Stock} fait échouer ce test. */
    @ParameterizedTest
    @EnumSource(Zone.class)
    @DisplayName("Une société n'apparaît qu'une fois par zone, même cotée sur deux places")
    void shouldKeepOneListingPerCompany(Zone zone) {
        List<String> labels = Arrays.stream(Field.values())
                .flatMap(field -> InstrumentService.findByFieldAndZone(field, zone).stream())
                .map(Instrument::getLabel)
                .toList();

        assertEquals(labels.stream().distinct().toList(), labels);
    }

    @Test
    @DisplayName("Garde Shell en euros, et une seule classe d'actions d'Alphabet")
    void shouldKeepChosenListing() {
        List<Instrument> oil = InstrumentService.findByFieldAndZone(Field.OIL_GAS_CONSUMABLE_FUELS, Zone.EUROPE);
        List<Instrument> media = InstrumentService.findByFieldAndZone(Field.INTERACTIVE_MEDIA_SERVICES, Zone.AMERICA);

        assertTrue(oil.contains(Stock.SHELL) && !oil.contains(Stock.SHEL));
        assertTrue(media.contains(Stock.GOOGL) && !media.contains(Stock.GOOG));
    }

    @Test
    @DisplayName("Seules les cotations secondaires sont retirées : 14 actions sur l'ensemble des zones")
    void shouldOnlyRemoveSecondaryListings() {
        long selected = Arrays.stream(Field.values())
                .mapToLong(field -> InstrumentService.findByFieldAndZone(field, Zone.EUROPE).size()
                        + InstrumentService.findByFieldAndZone(field, Zone.AMERICA).size())
                .sum();

        assertEquals(Stock.values().length - 14, selected);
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
