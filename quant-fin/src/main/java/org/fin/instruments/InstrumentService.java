package org.fin.instruments;

import java.util.*;

public class InstrumentService {

    /**
     * Actions dont la société est déjà représentée dans la même zone par une autre action. Leur paire serait presque
     * toujours cointégrée sans rien dire de l'économie : elle ne mesure que le change ou l'écart entre deux places. Cotation
     * gardée : en euros plutôt qu'en pence et en dollars américains plutôt que canadiens, comme le reste de la zone.
     */
    private static final Set<Stock> SECONDARY_LISTINGS = EnumSet.of(
            Stock.AIR_DE,   // Airbus : Paris
            Stock.STLAM,    // Stellantis : Paris
            Stock.STMMI,    // STMicroelectronics : Paris
            Stock.SOLB,     // Solvay : Bruxelles
            Stock.MTS,      // ArcelorMittal : Amsterdam
            Stock.SHEL,     // Shell : Amsterdam
            Stock.REL,      // RELX : Amsterdam
            Stock.ULVR,     // Unilever : Amsterdam
            Stock.IAG_GB,   // International Consolidated Airlines Group : Madrid
            Stock.SHOP_CA,  // Shopify : États-Unis
            Stock.TRI_CA,   // Thomson Reuters : États-Unis
            // Deux classes d'actions de la même société
            Stock.GOOG,     // Alphabet : classe A
            Stock.FOX,      // Fox : classe A
            Stock.NWS       // News Corp : classe A
    );

    /**
     * Recherche les instruments selon un secteur (Field) et/ou un Pays (Country).
     * Les filtres null sont ignorés.
     *
     * @param field   Le secteur d'activité (null pour ignorer)
     * @param country Le pays (null pour ignorer)
     * @return La liste des instruments correspondants.
     */
    public static List<Instrument> findInstruments(Field field, Country country) {
        return Arrays.stream(Stock.values())
                .filter(stock -> field == null || stock.getField() == field)
                .filter(stock -> country == null || stock.getCountry() == country)
                .map(stock -> (Instrument) stock)
                .toList();
    }

    /**
     * Recherche par secteur uniquement.
     */
    public static List<Instrument> findByField(Field field) {
        Objects.requireNonNull(field, "Field cannot be null");
        return findInstruments(field, null);
    }

    /**
     * Recherche par pays uniquement.
     */
    public static List<Instrument> findByCountry(Country country) {
        Objects.requireNonNull(country, "Country cannot be null");
        return findInstruments(null, country);
    }

    /**
     * Recherche par secteur dans tous les pays d'une zone, avec une seule action par société.
     */
    public static List<Instrument> findByFieldAndZone(Field field, Zone zone) {
        Objects.requireNonNull(field, "Field cannot be null");
        Objects.requireNonNull(zone, "Zone cannot be null");
        return Arrays.stream(Stock.values())
                .filter(stock -> stock.getField() == field && stock.getCountry().getZone() == zone)
                .filter(stock -> !SECONDARY_LISTINGS.contains(stock))
                .map(stock -> (Instrument) stock)
                .toList();
    }

    /**
     * Toutes les paires distinctes {i, j} des instruments, sans doublon ni paire (a, a).
     * Ordre déterministe : instruments triés par ticker, le premier de chaque paire a le plus petit ticker.
     * Sans ce tri, l'ordre d'un HashSet d'enums (hashCode d'identité) peut changer d'une exécution à l'autre.
     */
    public static List<Map.Entry<Instrument, Instrument>> combine(List<Instrument> instruments){
        Objects.requireNonNull(instruments, "instruments cannot be null");
        List<Instrument> sorted = instruments.stream()
                .distinct()
                .sorted(Comparator.comparing(Instrument::getTicker))
                .toList();
        List<Map.Entry<Instrument, Instrument>> results = new ArrayList<>();
        for (int i = 0 ; i < sorted.size(); i++){
            for (int j = i + 1; j < sorted.size(); j++){
                results.add(Map.entry(sorted.get(i), sorted.get(j)));
            }
        }
        return Collections.unmodifiableList(results);
    }
}
