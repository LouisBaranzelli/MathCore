package org.fin.chart;

import java.awt.Color;
import java.util.Objects;

/**
 * Niveau horizontal en pointillés (seuil, équilibre), toujours visible : l'échelle du panneau s'étend jusqu'à lui.
 *
 * @param text texte affiché au-dessus du niveau, à droite
 */
public record ChartLevel(double value, String text, Color color) {

    public ChartLevel {
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(color, "color must not be null");
    }
}
