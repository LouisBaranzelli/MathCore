package org.fin.strategies;

/** Motif d'une décision de sortie. */
public enum ExitReason {
    /** La relation ne tient plus ({@link Strategy#isStillValid} faux) : sortie quelle que soit la pression. */
    INVALIDATED,
    /** Pression de sortie de la stratégie au-dessus du seuil ({@link Strategy#sellPressure}). */
    SELL_PRESSURE
}
