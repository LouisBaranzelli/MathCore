package org.fin.definitions.assets;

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

    public static List<Map.Entry<Instrument, Instrument>> combine(List<Instrument> instruments){
        assert (instruments != null);
        List<Instrument> setInstruments = new ArrayList<>(new HashSet<>(instruments));
        List<Map.Entry<Instrument, Instrument>> results = new ArrayList<>();
        if (setInstruments.size() <= 1){
            return Collections.emptyList();
        } else {
            for (int i = 0 ; i<setInstruments.size(); i++){
                for (int j=i+1; j<setInstruments.size(); j++){
                    results.add(Map.entry(setInstruments.get(i), setInstruments.get(j)));
                }
            }
        }
        return Collections.unmodifiableList(results);
    }
}
