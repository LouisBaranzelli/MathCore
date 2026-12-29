package org.fin.strategies;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Motif d'une décision de sortie. Les trois premiers viennent de {@link Strategy#validity} : la relation ne tient plus,
 * sortie quelle que soit la pression.
 */
public enum ExitReason {
    /** Rupture de la relation ({@link Validity#BREAKDOWN}). */
    BREAKDOWN,
    /** Dérive de l'équilibre ({@link Validity#DRIFT}). */
    DRIFT,
    /** Calibration périmée ({@link Validity#EXPIRED}) : sert de time stop. */
    EXPIRED,
    /** Pression de sortie de la stratégie au-dessus du seuil ({@link Strategy#sellPressure}). */
    SELL_PRESSURE;

    private static final Logger log = LoggerFactory.getLogger(ExitReason.class);
    private static final String LOG_TAG = "[EXIT REASON]";

    /**
     * Motif de sortie d'une position dont la relation ne tient plus.
     *
     * @param validity cause de l'invalidité, différente de {@link Validity#VALID}
     */
    public static ExitReason of(Validity validity) {
        return switch (validity) {
            case BREAKDOWN -> BREAKDOWN;
            case DRIFT -> DRIFT;
            case EXPIRED -> EXPIRED;
            case VALID -> {
                log.error("{} invalidArgument reason=validRelation", LOG_TAG);
                throw new IllegalArgumentException("a valid relation is not an exit reason");
            }
        };
    }
}
