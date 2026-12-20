package org.fin.definitions.history;

/**
 * Découpage chronologique d'un contexte : estimation puis test, sans recouvrement d'information.
 * Toute bougie de {@code test} commence après la fin de toute bougie de {@code estimation},
 * quelle que soit l'unité de temps. Voir {@link DataContextSplitter}.
 *
 * @param estimation période d'estimation (bougies dont la période se termine au plus tard à la coupure)
 * @param test       période de test (bougies dont la période commence à la coupure ou après)
 * @param splitAt    date de coupure, même horloge que le contexte (epoch secondes, {@link org.series.TimeTools})
 */
public record TemporalSplit(DataContext estimation, DataContext test, long splitAt) {
}
