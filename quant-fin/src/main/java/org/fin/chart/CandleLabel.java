package org.fin.chart;

import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.util.Objects;

/**
 * Texte et flèche posés sur une bougie. {@link #buy} et {@link #sell} couvrent les cas courants, le constructeur permet
 * toute autre annotation.
 *
 * @param timestamp instant annoté (epoch secondes) ou date de la bougie, voir {@link CandleChart#add}
 * @param text      texte affiché au pied de la flèche
 * @param position  côté de la bougie où se place la flèche
 * @param color     couleur de la flèche
 */
public record CandleLabel(long timestamp, String text, Position position, Color color) {

    /** Côté de la bougie : sous le plus bas (flèche vers le haut) ou au-dessus du plus haut (flèche vers le bas). */
    public enum Position {
        BELOW, ABOVE
    }

    public CandleLabel {
        Objects.requireNonNull(position, "position must not be null");
        Objects.requireNonNull(color, "color must not be null");
        if (text == null || text.isBlank()) {
            LoggerFactory.getLogger(CandleLabel.class).error("[CANDLE LABEL] invalidArgument reason=blankText");
            throw new IllegalArgumentException("text must not be blank");
        }
    }

    public static CandleLabel buy(long timestamp) {
        return new CandleLabel(timestamp, "Achat", Position.BELOW, CandleChart.UP_COLOR);
    }

    public static CandleLabel sell(long timestamp) {
        return new CandleLabel(timestamp, "Vente", Position.ABOVE, CandleChart.DOWN_COLOR);
    }
}
