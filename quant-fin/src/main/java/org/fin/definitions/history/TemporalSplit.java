package org.fin.definitions.history;

/**
 * Découpage chronologique d'un contexte : estimation puis validation, sans recouvrement d'information.
 * Toute bougie de {@code outOfSample} commence après la fin de toute bougie de {@code inSample},
 * quelle que soit l'unité de temps. Voir {@link DataContextSplitter}.
 *
 * @param inSample    période d'estimation (bougies terminées au plus tard à la date de coupure)
 * @param outOfSample période de validation (bougies ouvertes au plus tôt à la date de coupure)
 * @param splitAt     date de coupure, même horloge que le contexte (epoch secondes, {@link org.series.TimeTools})
 */
public record TemporalSplit(DataContext inSample, DataContext outOfSample, long splitAt) {
}
