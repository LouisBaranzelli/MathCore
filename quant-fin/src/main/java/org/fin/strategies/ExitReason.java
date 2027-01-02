package org.fin.strategies;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Motif d'une décision de sortie. Les trois premiers viennent de {@link Strategy#validity} : la relation ne tient plus,
 * sortie quelle que soit la pression.
 */
public enum ExitReason {
    /** Rupture de la relation ({@link Validity#BREAKDOWN}). */
    BREAKDOWN(true),
    /** Dérive de l'équilibre ({@link Validity#DRIFT}). */
    DRIFT(true),
    /** Calibration périmée ({@link Validity#EXPIRED}) : sert de time stop. */
    EXPIRED(false),
    /** Pression de sortie de la stratégie au-dessus du seuil ({@link Strategy#sellPressure}). */
    SELL_PRESSURE(false);

    private static final Logger log = LoggerFactory.getLogger(ExitReason.class);
    private static final String LOG_TAG = "[EXIT REASON]";

    private final boolean failure;

    ExitReason(boolean failure) {
        this.failure = failure;
    }

    /** Vrai si la relation a cessé de tenir pendant la position. Une calibration seulement trop vieille n'est pas un échec. */
    public boolean isFailure() {
        return failure;
    }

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
