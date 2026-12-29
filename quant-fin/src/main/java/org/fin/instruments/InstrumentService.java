package org.fin.instruments;

import java.util.*;

public class InstrumentService {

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
     * Recherche par secteur dans tous les pays d'une zone.
     */
    public static List<Instrument> findByFieldAndZone(Field field, Zone zone) {
        Objects.requireNonNull(field, "Field cannot be null");
        Objects.requireNonNull(zone, "Zone cannot be null");
        return Arrays.stream(Stock.values())
                .filter(stock -> stock.getField() == field && stock.getCountry().getZone() == zone)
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
