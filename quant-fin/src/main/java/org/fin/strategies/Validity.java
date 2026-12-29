package org.fin.strategies;

/**
 * Verdict de {@link Strategy#validity} : la relation tient, ou la cause pour laquelle elle ne tient plus.
 * Vaut pour un candidat comme pour une position ouverte ; pour cette dernière, {@link ExitReason#of} en fait un motif
 * de sortie.
 */
public enum Validity {
    /** La relation tient toujours. */
    VALID,
    /** Rupture : l'écart courant est incompatible avec la calibration. */
    BREAKDOWN,
    /** Dérive : l'équilibre a glissé depuis la calibration. */
    DRIFT,
    /** Péremption : la calibration est trop ancienne, il faut recalibrer. */
    EXPIRED;

    public boolean isValid() {
        return this == VALID;
    }
}
