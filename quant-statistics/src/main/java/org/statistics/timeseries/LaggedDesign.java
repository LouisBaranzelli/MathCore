package org.statistics.timeseries;

import org.math.matrix.DenseMatrix;
import org.math.matrix.Matrix;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

/**
 * Briques pour construire la matrice de régression d'un modèle autorégressif :
 * différences, colonnes décalées, constante, tendance.
 * <p>
 * Convention d'alignement : une ligne de la matrice correspond à un indice j de la série de référence,
 * pour j = firstIndex … firstIndex + rowCount − 1. Toutes les colonnes d'une même matrice doivent
 * être construites avec les mêmes firstIndex et rowCount.
 * <p>
 * Exemple ADF à p retards, en indexant sur d = Δs (d(j) = s(j+1) − s(j)), avec firstIndex = p :
 * <pre>
 * y        = lag(d, 0, p, n)        // Δs(t)
 * niveau   = lag(s, 0, p, n)        // s(t−1)
 * retard i = lag(d, i, p, n)        // Δs(t−i)
 * </pre>
 */
public final class LaggedDesign {

    private static final Logger log = LoggerFactory.getLogger(LaggedDesign.class);
    private static final String LOG_TAG = "[LAGGED DESIGN]";

    private LaggedDesign() {
    }

    /** Différences premières d(j) = s(j+1) − s(j), de taille T − 1. */
    public static Vector difference(Vector series) {
        if (series == null) {
            log.error("{} invalidArgument reason=nullSeries", LOG_TAG);
            throw new NullPointerException("series must not be null");
        }
        if (series.size() < 2) {
            log.error("{} invalidArgument reason=seriesTooShort size={}", LOG_TAG, series.size());
            throw new IllegalArgumentException("series must have at least 2 values");
        }
        double[] values = new double[series.size() - 1];
        for (int j = 0; j < values.length; j++) {
            values[j] = series.getValue(j + 1) - series.getValue(j);
        }
        return new ArrayVector(values);
    }

    /**
     * Colonne v(j − lag) pour j = firstIndex … firstIndex + rowCount − 1.
     *
     * @param lag        décalage ≥ 0 (0 : la valeur courante)
     * @param firstIndex indice de la première ligne, ≥ lag
     * @param rowCount   nombre de lignes, ≥ 1
     */
    public static double[] lag(Vector v, int lag, int firstIndex, int rowCount) {
        if (v == null) {
            log.error("{} invalidArgument reason=nullVector", LOG_TAG);
            throw new NullPointerException("vector must not be null");
        }
        if (lag < 0 || rowCount < 1 || firstIndex - lag < 0 || firstIndex + rowCount - 1 - lag >= v.size()) {
            log.error("{} invalidArgument reason=outOfRange size={} lag={} firstIndex={} rowCount={}",
                    LOG_TAG, v.size(), lag, firstIndex, rowCount);
            throw new IllegalArgumentException("lagged window out of range: size=" + v.size()
                    + " lag=" + lag + " firstIndex=" + firstIndex + " rowCount=" + rowCount);
        }
        double[] column = new double[rowCount];
        for (int row = 0; row < rowCount; row++) {
            column[row] = v.getValue(firstIndex + row - lag);
        }
        return column;
    }

    /** Colonne de 1, pour la constante. */
    public static double[] constant(int rowCount) {
        requirePositiveRowCount(rowCount);
        double[] column = new double[rowCount];
        Arrays.fill(column, 1.0);
        return column;
    }

    /** Colonne firstValue, firstValue + 1, …, pour une tendance linéaire. */
    public static double[] trend(int firstValue, int rowCount) {
        requirePositiveRowCount(rowCount);
        double[] column = new double[rowCount];
        for (int row = 0; row < rowCount; row++) {
            column[row] = firstValue + row;
        }
        return column;
    }

    /** Matrice n × k dont les colonnes sont celles données, dans l'ordre. */
    public static Matrix design(double[]... columns) {
        if (columns == null || columns.length == 0) {
            log.error("{} invalidArgument reason=noColumn", LOG_TAG);
            throw new IllegalArgumentException("at least one column is required");
        }
        int rowCount = columns[0].length;
        double[][] rows = new double[rowCount][columns.length];
        for (int col = 0; col < columns.length; col++) {
            if (columns[col].length != rowCount) {
                log.error("{} invalidArgument reason=columnSizeMismatch column={} size={} expected={}",
                        LOG_TAG, col, columns[col].length, rowCount);
                throw new IllegalArgumentException("all columns must have the same size");
            }
            for (int row = 0; row < rowCount; row++) {
                rows[row][col] = columns[col][row];
            }
        }
        return new DenseMatrix(rows);
    }

    private static void requirePositiveRowCount(int rowCount) {
        if (rowCount < 1) {
            log.error("{} invalidArgument reason=nonPositiveRowCount rowCount={}", LOG_TAG, rowCount);
            throw new IllegalArgumentException("rowCount must be strictly positive");
        }
    }
}
