package org.statistics.timeseries;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.math.matrix.Matrix;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests de {@link LaggedDesign}.
 * Série de référence s = [10, 12, 11, 13, 12, 14], d = Δs = [2, −1, 2, −1, 2].
 */
@DisplayName("Construction de régresseurs décalés")
class LaggedDesignTest {

    private static final double EPSILON = 1e-12;

    private Vector series;
    private Vector differences;

    @BeforeEach
    void setUp() {
        series = new ArrayVector(10.0, 12.0, 11.0, 13.0, 12.0, 14.0);
        differences = LaggedDesign.difference(series);
    }

    @Nested
    @DisplayName("Différences premières")
    class DifferenceTest {

        @Test
        @DisplayName("Calcule s(j+1) − s(j)")
        void shouldComputeFirstDifferences() {
            assertArrayEquals(new double[]{2.0, -1.0, 2.0, -1.0, 2.0}, differences.toArray(), EPSILON);
        }

        @Test
        @DisplayName("Rejette une série nulle")
        void shouldRejectNull() {
            assertThrows(NullPointerException.class, () -> LaggedDesign.difference(null));
        }

        @Test
        @DisplayName("Rejette une série de moins de 2 valeurs")
        void shouldRejectTooShort() {
            assertThrows(IllegalArgumentException.class, () -> LaggedDesign.difference(new ArrayVector(1.0)));
        }
    }

    @Nested
    @DisplayName("Colonnes décalées")
    class LagTest {

        /** Exemple ADF lags = 1, n = 4 lignes : s et d se terminent au même instant. */
        @Test
        @DisplayName("Renvoie y = Δs(t), terminé sur la dernière différence")
        void shouldBuildResponse() {
            assertArrayEquals(new double[]{-1.0, 2.0, -1.0, 2.0}, LaggedDesign.lag(differences, 0, 4), EPSILON);
        }

        @Test
        @DisplayName("Renvoie le niveau s(t−1) aligné sur les mêmes lignes")
        void shouldBuildLevel() {
            assertArrayEquals(new double[]{12.0, 11.0, 13.0, 12.0}, LaggedDesign.lag(series, 1, 4), EPSILON);
        }

        @Test
        @DisplayName("Renvoie le retard Δs(t−1) aligné sur les mêmes lignes")
        void shouldBuildLaggedDifference() {
            assertArrayEquals(new double[]{2.0, -1.0, 2.0, -1.0}, LaggedDesign.lag(differences, 1, 4), EPSILON);
        }

        /** La fenêtre la plus longue possible : rowCount + lag = taille. */
        @Test
        @DisplayName("Accepte une fenêtre qui remonte jusqu'au premier élément")
        void shouldAcceptFullWindow() {
            assertArrayEquals(new double[]{2.0, -1.0, 2.0}, LaggedDesign.lag(differences, 2, 3), EPSILON);
        }

        /** Décalage négatif, fenêtre vide, ou fenêtre qui remonterait avant le début. */
        @ParameterizedTest(name = "lag={0} rowCount={1}")
        @CsvSource({
                "2, 4",
                "0, 6",
                "-1, 2",
                "0, 0"
        })
        @DisplayName("Rejette une fenêtre hors de la série")
        void shouldRejectOutOfRange(int lag, int rowCount) {
            assertThrows(IllegalArgumentException.class, () -> LaggedDesign.lag(differences, lag, rowCount));
        }

        @Test
        @DisplayName("Rejette un vecteur nul")
        void shouldRejectNull() {
            assertThrows(NullPointerException.class, () -> LaggedDesign.lag(null, 0, 1));
        }
    }

    @Nested
    @DisplayName("Colonnes déterministes")
    class DeterministicTest {

        @Test
        @DisplayName("Construit une colonne de 1")
        void shouldBuildConstant() {
            assertArrayEquals(new double[]{1.0, 1.0, 1.0}, LaggedDesign.constant(3), EPSILON);
        }

        @Test
        @DisplayName("Construit une tendance 1, 2, …, n")
        void shouldBuildTrend() {
            assertArrayEquals(new double[]{1.0, 2.0, 3.0}, LaggedDesign.trend(3), EPSILON);
        }

        @ParameterizedTest(name = "rowCount = {0}")
        @ValueSource(ints = {0, -1})
        @DisplayName("Rejette un nombre de lignes nul ou négatif")
        void shouldRejectNonPositiveRowCount(int rowCount) {
            assertThrows(IllegalArgumentException.class, () -> LaggedDesign.constant(rowCount));
        }
    }

    @Nested
    @DisplayName("Assemblage de la matrice")
    class DesignTest {

        @Test
        @DisplayName("Place chaque colonne à son rang")
        void shouldAssembleColumns() {
            Matrix x = LaggedDesign.design(LaggedDesign.constant(4), LaggedDesign.lag(series, 1, 4));

            assertEquals(4, x.rowCount());
            assertEquals(2, x.columnCount());
            assertEquals(1.0, x.get(2, 0), EPSILON);
            assertEquals(13.0, x.get(2, 1), EPSILON);
        }

        @Test
        @DisplayName("Rejette des colonnes de tailles différentes")
        void shouldRejectColumnSizeMismatch() {
            assertThrows(IllegalArgumentException.class,
                    () -> LaggedDesign.design(LaggedDesign.constant(3), LaggedDesign.constant(4)));
        }

        @Test
        @DisplayName("Rejette une matrice sans colonne")
        void shouldRejectNoColumn() {
            assertThrows(IllegalArgumentException.class, LaggedDesign::design);
        }
    }
}
