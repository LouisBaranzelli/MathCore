package org.fin.instruments;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.ZoneIdEnum;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cohérence des constantes de {@link Stock}, en particulier des actions américaines. */
@DisplayName("Cohérence des actions")
class StockTest {

    private static final List<Stock> US_STOCKS = Arrays.stream(Stock.values())
            .filter(stock -> stock.getCountry() == Country.US)
            .toList();

    @Test
    @DisplayName("Chaque ticker n'apparaît qu'une fois")
    void shouldHaveUniqueTickers() {
        long distinct = Arrays.stream(Stock.values()).map(Stock::getTicker).distinct().count();

        assertEquals(Stock.values().length, distinct);
    }

    @Test
    @DisplayName("Les actions américaines sont en dollars, à l'heure de New York")
    void shouldUseDollarAndNewYorkTime() {
        assertTrue(US_STOCKS.stream().allMatch(stock -> stock.getCurrency() == Currency.USD
                && stock.getZoneIdEnum() == ZoneIdEnum.AMERICA_NEW_YORK));
    }

    // Yahoo écrit les classes d'actions avec un tiret (BRK-B), alors que le point y désigne la place de cotation.
    @Test
    @DisplayName("Les tickers américains ne contiennent pas de point")
    void shouldUseYahooClassSeparator() {
        assertEquals("BRK-B", Stock.BRK_B.getTicker());
        assertTrue(US_STOCKS.stream().noneMatch(stock -> stock.getTicker().contains(".")));
    }

    // Le nom et le pays désignent le fichier CSV : un doublon mélangerait les bougies de deux actions.
    @Test
    @DisplayName("Deux actions n'ont jamais le même nom dans le même pays")
    void shouldHaveUniqueLabelPerCountry() {
        long distinct = Arrays.stream(Stock.values())
                .map(stock -> stock.getLabel().toLowerCase(Locale.ROOT) + "_" + stock.getCountry())
                .distinct()
                .count();

        assertEquals(Stock.values().length, distinct);
    }

    @Test
    @DisplayName("Les libellés américains sont des noms de fichier valides sous Windows")
    void shouldHaveFileSafeLabels() {
        assertTrue(US_STOCKS.stream().noneMatch(stock -> stock.getLabel().matches(".*[\\\\/:*?\"<>|].*")));
    }
}
