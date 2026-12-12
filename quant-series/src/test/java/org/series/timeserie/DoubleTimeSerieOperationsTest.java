package org.series.timeserie;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
/**
 * Tests unitaires de {@link DoubleTimeSerieOperations} : construction,
 * soustraction terme à terme (`minus`) et validation de compatibilité.
 *
 * Points non spécifiés / à surveiller :
 * - Précision flottante IEEE 754 (soustraction directe de `double` sans tolérance).
 * - Gestion de `NaN`, `Infinity` et dépassements de capacité (`double` / `long`).
 * - Immuabilité et sécurité concurrentielle liées à `ImmutableDoubleTimeSerie` et `IrregularTimeGrid`.
 */
class DoubleTimeSerieOperationsTest {

    private long[] timestamps;
    private DoubleTimeSerie baseSerie;
    private DoubleTimeSerieOperations operations;

    /**
     * Initialise une série de référence synchronisée de deux points avant chaque test.
     */
    @BeforeEach
    void setUp() throws InvalidTimeSerieException {
        timestamps = new long[]{1_700_000_000_000L, 1_700_000_060_000L};
        baseSerie = createSerie(timestamps, new double[]{100.0, 50.0});
        operations = new DoubleTimeSerieOperations(baseSerie);
    }

    @Nested
    class MinusTest
    {
        /**
         * Vérifie que le constructeur rejette une série de référence nulle.
         */
        @Test
        void constructorShouldThrowWhenTimeSerieIsNull() {
            // Arrange & Act & Assert
            assertThrows(NullPointerException.class, () -> new DoubleTimeSerieOperations(null));
        }

        /**
         * Vérifie la soustraction nominale de deux séries synchronisées de même taille.
         */
        @Test
        void minusShouldSubtractValuesWhenSeriesAreAligned() throws InvalidTimeSerieException {
            // Arrange
            DoubleTimeSerie other = createSerie(timestamps, new double[]{25.0, 20.0});

            // Act
            DoubleTimeSerie result = operations.minus(other);

            // Assert
            assertNotNull(result);
            assertTrue(result.size() == 2);
            assertEquals(timestamps[0], result.getTimestamp(0));
            assertEquals(timestamps[1], result.getTimestamp(1));
            assertEquals(75.0, result.getValue(0), 1e-12);
            assertEquals(30.0, result.getValue(1), 1e-12);
        }

        /**
         * Vérifie le comportement avec des valeurs négatives et nulles.
         */
        @ParameterizedTest
        @CsvSource({
                "0.0, 0.0",
                "-10.5, -5.5",
                "150.0, 80.0"
        })
        void minusShouldHandleZeroAndNegativeValues(double subtrahend0, double subtrahend1)
                throws InvalidTimeSerieException {
            // Arrange
            DoubleTimeSerie other = createSerie(timestamps, new double[]{subtrahend0, subtrahend1});

            // Act
            DoubleTimeSerie result = operations.minus(other);

            // Assert
            assertTrue(result.size() == 2);
            assertEquals(100.0 - subtrahend0, result.getValue(0), 1e-12);
            assertEquals(50.0 - subtrahend1, result.getValue(1), 1e-12);
        }

        /**
         * Vérifie que `minus` lève une exception lorsque la seconde série est nulle.
         */
        @ParameterizedTest
        @NullSource
        void minusShouldThrowWhenOtherIsNull(DoubleTimeSerie nullSerie) {
            // Arrange & Act & Assert
            assertThrows(NullPointerException.class, () -> operations.minus(nullSerie));
        }

        /**
         * Vérifie qu'une différence de taille lève une `IllegalArgumentException`.
         */
        @Test
        void minusShouldThrowWhenSizesDiffer() throws InvalidTimeSerieException {
            // Arrange
            DoubleTimeSerie smallerSerie = createSerie(new long[]{timestamps[0]}, new double[]{10.0});

            // Act & Assert
            IllegalArgumentException exception = assertThrows(
                    IllegalArgumentException.class,
                    () -> operations.minus(smallerSerie)
            );
            assertTrue(exception.getMessage().contains("size different"));
        }

        /**
         * Vérifie qu'une désynchronisation des timestamps lève une `IllegalArgumentException`.
         */
        @Test
        void minusShouldThrowWhenTimestampsAreNotSynchronized() throws InvalidTimeSerieException {
            // Arrange
            long[] unsyncedTimestamps = new long[]{timestamps[0], timestamps[1] + 1_000L};
            DoubleTimeSerie unsyncedSerie = createSerie(unsyncedTimestamps, new double[]{10.0, 10.0});

            // Act & Assert
            IllegalArgumentException exception = assertThrows(
                    IllegalArgumentException.class,
                    () -> operations.minus(unsyncedSerie)
            );
            assertTrue(exception.getMessage().contains("time not sync"));
        }

        /**
         * Test exploratoire sur une série vide (`size == 0`) : pertinent car les contrôles de
         * taille et de timestamps passent, mais `IrregularTimeGrid` peut rejeter un tableau vide.
         */
        @Test
        @Disabled("À vérifier : comportement attendu sur série vide et support par IrregularTimeGrid")
        void minusShouldHandleEmptySeries() throws InvalidTimeSerieException {
            // Arrange
            long[] emptyTs = new long[]{};
            double[] emptyValues = new double[]{};
            DoubleTimeSerie emptyA = createSerie(emptyTs, emptyValues);
            DoubleTimeSerie emptyB = createSerie(emptyTs, emptyValues);
            DoubleTimeSerieOperations emptyOps = new DoubleTimeSerieOperations(emptyA);

            // Act
            DoubleTimeSerie result = emptyOps.minus(emptyB);

            // Assert
            assertTrue(result.size() == 0);
        }

    }

    @Nested
    class MultiplyScalarTest{

        private long[] timestamps;
        private DoubleTimeSerie baseSerie;
        private DoubleTimeSerieOperations operations;

        /**
         * Initialise une série de référence de deux points avant chaque test.
         */
        @BeforeEach
        void setUp() throws InvalidTimeSerieException {
            timestamps = new long[]{1_700_000_000_000L, 1_700_000_060_000L};
            baseSerie = createSerie(timestamps, new double[]{10.0, -25.5});
            operations = new DoubleTimeSerieOperations(baseSerie);
        }

        /**
         * Vérifie la multiplication nominale par un scalaire positif et la conservation des timestamps.
         */
        @Test
        @DisplayName("multiply : multiplie chaque valeur par un scalaire positif et conserve les timestamps")
        void multiplyShouldScaleValuesAndPreserveTimestamps() throws InvalidTimeSerieException {
            // Arrange
            double scalar = 2.0;

            // Act
            DoubleTimeSerie result = operations.multiply(scalar);

            // Assert
            assertNotNull(result);
            assertTrue(result.size() == 2);
            assertTrue(result.getTimestamp(0) == timestamps[0]);
            assertTrue(result.getTimestamp(1) == timestamps[1]);
            assertEquals(20.0, result.getValue(0), 1e-12);
            assertEquals(-51.0, result.getValue(1), 1e-12);
        }

        /**
         * Vérifie les scalaires neutre (1.0), nul (0.0) et négatifs.
         */
        @ParameterizedTest(name = "scalaire = {0}")
        @ValueSource(doubles = {1.0, 0.0, -1.0, -2.5, 0.5})
        @DisplayName("multiply : gère scalaire unitaire, nul et négatif")
        void multiplyShouldHandleIdentityZeroAndNegativeScalars(double scalar) throws InvalidTimeSerieException {
            // Arrange & Act
            DoubleTimeSerie result = operations.multiply(scalar);

            // Assert
            assertTrue(result.size() == 2);
            assertEquals(scalar * 10.0, result.getValue(0), 1e-12);
            assertEquals(scalar * -25.5, result.getValue(1), 1e-12);
        }

        /**
         * Vérifie différents couples (valeur initiale, scalaire) incluant valeurs nulles et négatives.
         */
        @ParameterizedTest(name = "val0={0}, val1={1}, scalar={2}")
        @CsvSource({
                "0.0, 0.0, 5.0",
                "-4.0, 8.0, -3.0",
                "12.5, -6.25, 0.0"
        })
        @DisplayName("multiply : calcule le produit pour diverses combinaisons de valeurs et scalaires")
        void multiplyShouldComputeExpectedProductsForVariousInputs(double v0, double v1, double scalar)
                throws InvalidTimeSerieException {
            // Arrange
            DoubleTimeSerie serie = createSerie(timestamps, new double[]{v0, v1});
            DoubleTimeSerieOperations ops = new DoubleTimeSerieOperations(serie);

            // Act
            DoubleTimeSerie result = ops.multiply(scalar);

            // Assert
            assertTrue(result.size() == 2);
            assertEquals(scalar * v0, result.getValue(0), 1e-12);
            assertEquals(scalar * v1, result.getValue(1), 1e-12);
        }

        /**
         * Test exploratoire sur une série vide (`size == 0`) : pertinent pour vérifier si
         * `IrregularTimeGrid` / `ImmutableDoubleTimeSerie` accepte une série vide sans erreur.
         */
        @Test
        @Disabled("À vérifier : comportement sur série vide et support par IrregularTimeGrid")
        @DisplayName("multiply (exploratoire) : comportement sur une série vide")
        void multiplyShouldHandleEmptySerie() throws InvalidTimeSerieException {
            // Arrange
            DoubleTimeSerie emptySerie = createSerie(new long[]{}, new double[]{});
            DoubleTimeSerieOperations emptyOps = new DoubleTimeSerieOperations(emptySerie);

            // Act
            DoubleTimeSerie result = emptyOps.multiply(3.0);

            // Assert
            assertTrue(result.size() == 0);
        }

    }

    private DoubleTimeSerie createSerie(long[] ts, double[] values) throws InvalidTimeSerieException {
        TimeGrid grid = new IrregularTimeGrid(ts);
        return new ImmutableDoubleTimeSerie(grid, values);
    }
}
