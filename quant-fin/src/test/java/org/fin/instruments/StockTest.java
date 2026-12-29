package org.fin.instruments;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.ZoneIdEnum;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cohérence des constantes de {@link Stock}. */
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

    // Deux cotations d'une même société forment une paire presque toujours cointégrée, sans intérêt pour le pairs trading.
    @Test
    @DisplayName("Une société n'est présente qu'une fois par zone, même cotée sur deux places")
    void shouldHaveUniqueLabelPerZone() {
        long distinct = Arrays.stream(Stock.values())
                .map(stock -> stock.getLabel().toLowerCase(Locale.ROOT) + "_" + stock.getCountry().getZone())
                .distinct()
                .count();

        assertEquals(Stock.values().length, distinct);
    }

    @Test
    @DisplayName("Les libellés sont des noms de fichier valides sous Windows")
    void shouldHaveFileSafeLabels() {
        assertTrue(Arrays.stream(Stock.values()).noneMatch(stock -> stock.getLabel().matches(".*[\\\\/:*?\"<>|].*")));
    }

    // Yahoo donne les cours de Londres en pence : une devise GBP fausserait toute conversion d'un facteur 100.
    @Test
    @DisplayName("Les actions britanniques sont en pence, à l'heure de Londres, sauf Metlen cotée en euros")
    void shouldUsePenceAndLondonTime() {
        List<Stock> british = stocksOf(Country.GB);

        assertEquals(95, british.size());
        assertEquals(Currency.EUR, Stock.MTLN.getCurrency());
        assertTrue(british.stream().filter(stock -> stock != Stock.MTLN).allMatch(stock -> stock.getCurrency() == Currency.GBX));
        assertTrue(british.stream().allMatch(stock -> stock.getTicker().endsWith(".L")
                && stock.getZoneIdEnum() == ZoneIdEnum.EUROPE_LONDON));
    }

    @Test
    @DisplayName("Les actions néerlandaises sont en euros, à l'heure d'Amsterdam")
    void shouldUseEuroAndAmsterdamTime() {
        List<Stock> dutch = stocksOf(Country.NL);

        assertEquals(29, dutch.size());
        assertTrue(dutch.stream().allMatch(stock -> stock.getTicker().endsWith(".AS")
                && stock.getCurrency() == Currency.EUR
                && stock.getZoneIdEnum() == ZoneIdEnum.EUROPE_PARIS));
    }

    @Test
    @DisplayName("Les actions canadiennes sont en dollars canadiens, à l'heure de Toronto")
    void shouldUseCanadianDollarAndTorontoTime() {
        List<Stock> canadian = stocksOf(Country.CA);

        assertEquals(57, canadian.size());
        assertTrue(canadian.stream().allMatch(stock -> stock.getTicker().endsWith(".TO")
                && stock.getCurrency() == Currency.CAD
                && stock.getZoneIdEnum() == ZoneIdEnum.AMERICA_TORONTO));
    }

    // Le seul point permis est celui de la place de cotation : BT.A s'écrit BT-A.L chez Yahoo.
    @Test
    @DisplayName("Les classes d'actions de Londres et Toronto s'écrivent avec un tiret")
    void shouldUseDashForShareClassWithExchangeSuffix() {
        assertEquals("BT-A.L", Stock.BT_A.getTicker());
        assertEquals("TECK-B.TO", Stock.TECK_B.getTicker());
        assertTrue(Stream.of(Country.GB, Country.NL, Country.CA)
                .flatMap(country -> stocksOf(country).stream())
                .allMatch(stock -> stock.getTicker().matches("[A-Z0-9-]+\\.(L|AS|TO)")));
    }

    private static List<Stock> stocksOf(Country country) {
        return Arrays.stream(Stock.values()).filter(stock -> stock.getCountry() == country).toList();
    }
}
