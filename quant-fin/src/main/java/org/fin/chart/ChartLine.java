package org.fin.chart;

import org.fin.candles.CandleTimeSerie;
import org.math.vector.Vector;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.util.List;
import java.util.Objects;

/**
 * Courbe d'un panneau, voir {@link CandleChart#addLines} : une valeur par bougie de {@code serie} (prix de clôture,
 * spread, indicateur).
 *
 * @param name   nom affiché dans la légende
 * @param serie  bougies qui donnent les dates des valeurs ; leurs prix ne sont pas dessinés
 * @param values valeurs, dans l'ordre des bougies et en même nombre
 * @param color  couleur de la courbe
 * @param labels annotations posées sur la courbe
 */
public record ChartLine(String name, CandleTimeSerie serie, Vector values, Color color, List<CandleLabel> labels) {

    public ChartLine {
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(serie, "serie must not be null");
        Objects.requireNonNull(values, "values must not be null");
        Objects.requireNonNull(color, "color must not be null");
        labels = List.copyOf(Objects.requireNonNull(labels, "labels must not be null"));
        if (values.size() != serie.size()) {
            LoggerFactory.getLogger(ChartLine.class).error("[CHART LINE] invalidArgument reason=sizeMismatch name={} values={} candles={}",
                    name, values.size(), serie.size());
            throw new IllegalArgumentException("a line needs exactly one value per candle");
        }
    }
}
