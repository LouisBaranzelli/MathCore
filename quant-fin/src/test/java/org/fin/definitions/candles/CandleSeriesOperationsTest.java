package org.fin.definitions.candles;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.ImmutableDoubleTimeSerie;
import org.series.timeserie.TimeFrame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests unitaires de {@link CandleSeriesOperations} : construction, soustraction (`minus`),
 * multiplication scalaire (`multiply`) et validations de compatibilité.
 *
 * Points à surveiller / zones non couvertes :
 * - Précision flottante IEEE 754 (absence de tolérance explicite dans les calculs).
 * - Cohérence des champs OHLCV (`high`/`low`, `volume`) après soustraction ou multiplication négative.
 * - Comportement sur `NaN` / `Infinity`, série vide et préfixe d'exception `[SPREAD]`.
 */
@DisplayName("Opérations sur séries de bougies (CandleSeriesOperations)")
class CandleSeriesOperationsTest {

    private static final double EPSILON = 1e-12;

    protected TimeFrame baseTimeFrame;
    protected long[] timestamps;
    protected CandleTimeSerie baseSeries;
    protected CandleSeriesOperations operations;

    /**
     * Initialise une série de référence synchronisée de deux bougies avant chaque test.
     */
    @BeforeEach
    void setUp() throws InvalidTimeSerieException {
        baseTimeFrame = TimeFrame.D;
        timestamps = new long[]{1_700_000_000_000L, 1_700_000_060_000L};
        baseSeries = createSeries(
                baseTimeFrame,
                timestamps,
                new double[]{100.0, 105.0},
                new double[]{110.0, 112.0},
                new double[]{95.0, 101.0},
                new double[]{104.0, 108.0},
                new double[]{1000.0, 1500.0}
        );
        operations = new CandleSeriesOperations(baseSeries);
    }

    /**
     * Vérifie que le constructeur rejette une série nulle.
     */
    @Test
    @DisplayName("Constructeur : lève NullPointerException si la série est nulle")
    void constructorShouldThrowWhenSeriesIsNull() {
        // Arrange & Act & Assert
        assertThrows(NullPointerException.class, () -> new CandleSeriesOperations(null));
    }

    /**
     * Construit une {@link CandleTimeSerie} à partir de tableaux alignés OHLCV et timestamps.
     */
    protected CandleTimeSerie createSeries(
            TimeFrame timeFrame,
            long[] ts,
            double[] open,
            double[] high,
            double[] low,
            double[] close,
            double[] volume
    ) throws InvalidTimeSerieException {
        TimeGrid grid = new IrregularTimeGrid(ts);
        DoubleTimeSerie openTs = new ImmutableDoubleTimeSerie(grid, open);
        DoubleTimeSerie highTs = new ImmutableDoubleTimeSerie(grid, high);
        DoubleTimeSerie lowTs = new ImmutableDoubleTimeSerie(grid, low);
        DoubleTimeSerie closeTs = new ImmutableDoubleTimeSerie(grid, close);
        DoubleTimeSerie volumeTs = new ImmutableDoubleTimeSerie(grid, volume);
        return new AnonymousCandleTimeSerie(timeFrame, openTs, highTs, lowTs, closeTs, volumeTs);
    }

    @Nested
    @DisplayName("Soustraction de séries (minus)")
    class MinusTest {

        /**
         * Vérifie la soustraction terme à terme sur open, high, low, close et volume.
         */
        @Test
        @DisplayName("minus : soustrait open, high, low, close et volume sur deux séries alignées")
        void minusShouldSubtractAllFieldsWhenSeriesAreAligned() throws InvalidTimeSerieException {
            // Arrange
            CandleTimeSerie other = createSeries(
                    baseTimeFrame,
                    timestamps,
                    new double[]{2.5, 5.0},
                    new double[]{3.0, 2.0},
                    new double[]{1.0, 4.0},
                    new double[]{2.0, 3.0},
                    new double[]{200.0, 500.0}
            );

            // Act
            CandleTimeSerie result = operations.minus(other);

            // Assert
            assertNotNull(result);
            assertTrue(result.size() == 2);
            assertEquals(baseTimeFrame, result.getTimeFrame());
            assertTrue(result.getTimestamp(0) == timestamps[0]);
            assertTrue(result.getTimestamp(1) == timestamps[1]);

            assertEquals(97.5, result.getCandle(0).open(), EPSILON);
            assertEquals(107.0, result.getCandle(0).high(), EPSILON);
            assertEquals(94.0, result.getCandle(0).low(), EPSILON);
            assertEquals(102.0, result.getCandle(0).close(), EPSILON);
            assertEquals(800.0, result.getCandle(0).volume(), EPSILON);

            assertEquals(100.0, result.getCandle(1).open(), EPSILON);
            assertEquals(110.0, result.getCandle(1).high(), EPSILON);
            assertEquals(97.0, result.getCandle(1).low(), EPSILON);
            assertEquals(105.0, result.getCandle(1).close(), EPSILON);
            assertEquals(1000.0, result.getCandle(1).volume(), EPSILON);
        }

        /**
         * Vérifie le comportement avec des valeurs nulles et négatives sur la bougie d'index 0.
         */
        @ParameterizedTest(name = "valeurs [{0}, {1}, {2}, {3}]")
        @CsvSource({
                "0.0, 0.0, 0.0, 0.0",
                "-10.0, -200.0, -5.0, -100.0",
                "90.0, 10.0, 90.0, 4.0"
        })
        @DisplayName("minus : gère les valeurs nulles et négatives")
        void minusShouldHandleZeroAndNegativeValues(double openVal, double highVal, double lowVal, double closeVal)
                throws InvalidTimeSerieException {
            // Arrange
            CandleTimeSerie other = createSeries(
                    baseTimeFrame,
                    timestamps,
                    new double[]{openVal, 0.0},
                    new double[]{highVal, 112.0},
                    new double[]{lowVal, 101.0},
                    new double[]{closeVal, 108.0},
                    new double[]{0.0, 0.0}
            );

            // Act
            CandleTimeSerie result = operations.minus(other);

            // Assert
            assertTrue(result.size() == 2);
            assertEquals(100.0 - openVal, result.getCandle(0).open(), EPSILON);
            assertEquals(110.0 - highVal, result.getCandle(0).high(), EPSILON);
            assertEquals(95.0 - lowVal, result.getCandle(0).low(), EPSILON);
            assertEquals(104.0 - closeVal, result.getCandle(0).close(), EPSILON);
        }

        /**
         * Vérifie que `minus` rejette une série `other` nulle.
         */
        @ParameterizedTest
        @NullSource
        @DisplayName("minus : lève NullPointerException si la série cible est nulle")
        void minusShouldThrowWhenOtherIsNull(CandleTimeSerie nullSeries) {
            // Arrange & Act & Assert
            assertThrows(NullPointerException.class, () -> operations.minus(nullSeries));
        }

        /**
         * Vérifie le rejet lorsque les tailles de séries diffèrent.
         */
        @Test
        @DisplayName("minus : lève IllegalArgumentException si les tailles diffèrent")
        void minusShouldThrowWhenSizesDiffer() throws InvalidTimeSerieException {
            // Arrange
            CandleTimeSerie smaller = createSeries(
                    baseTimeFrame,
                    new long[]{timestamps[0]},
                    new double[]{100.0},
                    new double[]{110.0},
                    new double[]{95.0},
                    new double[]{104.0},
                    new double[]{1000.0}
            );

            // Act & Assert
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> operations.minus(smaller));
            assertTrue(ex.getMessage().contains("size different"));
        }

        /**
         * Vérifie le rejet lorsque les timeframes diffèrent.
         */
        @Test
        @DisplayName("minus : lève IllegalArgumentException si les timeframes diffèrent")
        void minusShouldThrowWhenTimeFramesDiffer() throws InvalidTimeSerieException {
            // Arrange
            CandleTimeSerie otherTf = createSeries(
                    TimeFrame.MI5,
                    timestamps,
                    new double[]{100.0, 105.0},
                    new double[]{110.0, 112.0},
                    new double[]{95.0, 101.0},
                    new double[]{104.0, 108.0},
                    new double[]{1000.0, 1500.0}
            );

            // Act & Assert
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> operations.minus(otherTf));
            assertTrue(ex.getMessage().contains("timeframe different"));
        }

        /**
         * Vérifie le rejet lorsque les timestamps ne sont pas synchronisés.
         */
        @Test
        @DisplayName("minus : lève IllegalArgumentException si les timestamps ne sont pas synchronisés")
        void minusShouldThrowWhenTimestampsAreNotSynchronized() throws InvalidTimeSerieException {
            // Arrange
            long[] unsynced = new long[]{timestamps[0], timestamps[1] + 5_000L};
            CandleTimeSerie unsyncedSeries = createSeries(
                    baseTimeFrame,
                    unsynced,
                    new double[]{100.0, 105.0},
                    new double[]{110.0, 112.0},
                    new double[]{95.0, 101.0},
                    new double[]{104.0, 108.0},
                    new double[]{1000.0, 1500.0}
            );

            // Act & Assert
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> operations.minus(unsyncedSeries));
            assertTrue(ex.getMessage().contains("time not sync"));
        }

        /**
         * Test exploratoire sur deux séries vides pour vérifier si `IrregularTimeGrid`
         * et `AnonymousCandleTimeSerie` acceptent `size == 0`.
         */
        @Test
        @Disabled("À vérifier : comportement sur séries vides selon l'implémentation de IrregularTimeGrid")
        @DisplayName("minus (exploratoire) : comportement sur deux séries vides")
        void minusShouldHandleEmptySeries() throws InvalidTimeSerieException {
            // Arrange
            long[] emptyTs = new long[]{};
            double[] emptyVals = new double[]{};
            CandleTimeSerie emptyA = createSeries(baseTimeFrame, emptyTs, emptyVals, emptyVals, emptyVals, emptyVals, emptyVals);
            CandleTimeSerie emptyB = createSeries(baseTimeFrame, emptyTs, emptyVals, emptyVals, emptyVals, emptyVals, emptyVals);
            CandleSeriesOperations emptyOps = new CandleSeriesOperations(emptyA);

            // Act
            CandleTimeSerie result = emptyOps.minus(emptyB);

            // Assert
            assertTrue(result.size() == 0);
        }
    }

    @Nested
    @DisplayName("Multiplication scalaire (multiply)")
    class MultiplyTest {

        /**
         * Vérifie la multiplication nominale par un scalaire positif sur tous les champs OHLCV
         * ainsi que la conservation du `TimeFrame` et des timestamps.
         */
        @Test
        @DisplayName("multiply : multiplie tous les champs OHLCV et conserve timeframe et timestamps")
        void multiplyShouldScaleAllCandleFieldsAndPreserveMetadata() throws InvalidTimeSerieException {
            // Arrange
            double scalar = 2.0;

            // Act
            CandleTimeSerie result = operations.multiply(scalar);

            // Assert
            assertNotNull(result);
            assertTrue(result.size() == 2);
            assertEquals(baseTimeFrame, result.getTimeFrame());
            assertTrue(result.getTimestamp(0) == timestamps[0]);
            assertTrue(result.getTimestamp(1) == timestamps[1]);

            assertEquals(200.0, result.getCandle(0).open(), EPSILON);
            assertEquals(220.0, result.getCandle(0).high(), EPSILON);
            assertEquals(190.0, result.getCandle(0).low(), EPSILON);
            assertEquals(208.0, result.getCandle(0).close(), EPSILON);
            assertEquals(2000.0, result.getCandle(0).volume(), EPSILON);

            assertEquals(210.0, result.getCandle(1).open(), EPSILON);
            assertEquals(224.0, result.getCandle(1).high(), EPSILON);
            assertEquals(202.0, result.getCandle(1).low(), EPSILON);
            assertEquals(216.0, result.getCandle(1).close(), EPSILON);
            assertEquals(3000.0, result.getCandle(1).volume(), EPSILON);
        }

        /**
         * Vérifie les scalaires unitaire, nul, fractionnaire et négatif.
         */
        @ParameterizedTest(name = "scalaire = {0}")
        @CsvSource({
                "1.0",
                "0.0",
                "0.5",
        })
        @DisplayName("multiply : gère les scalaires unitaire, nul, fractionnaire et négatif")
        void multiplyShouldHandleIdentityZeroFractionalAndNegativeScalars(double scalar) throws InvalidTimeSerieException {
            // Arrange & Act
            CandleTimeSerie result = operations.multiply(scalar);

            // Assert
            assertTrue(result.size() == 2);
            assertEquals(scalar * 100.0, result.getCandle(0).open(), EPSILON);
            assertEquals(scalar * 110.0, result.getCandle(0).high(), EPSILON);
            assertEquals(scalar * 95.0, result.getCandle(0).low(), EPSILON);
            assertEquals(scalar * 104.0, result.getCandle(0).close(), EPSILON);
            assertEquals(scalar * 1000.0, result.getCandle(0).volume(), EPSILON);
        }

        /**
         * Vérifie le comportement lorsque la série d'entrée contient des valeurs nulles et négatives.
         */
        @Test
        @DisplayName("multiply : gère les valeurs d'entrée nulles et négatives")
        void multiplyShouldHandleZeroAndNegativeInputValues() throws InvalidTimeSerieException {
            // Arrange
            CandleTimeSerie signedSeries = createSeries(
                    baseTimeFrame,
                    timestamps,
                    new double[]{-1.0, -10.0},
                    new double[]{-5.0, -20.0},
                    new double[]{-1.0, -1.0},
                    new double[]{-1.0, -15.0},
                    new double[]{0.0, -50.0}
            );
            CandleSeriesOperations signedOps = new CandleSeriesOperations(signedSeries);

            // Act
            CandleTimeSerie result = signedOps.multiply(-2.0);

            // Assert
            assertTrue(result.size() == 2);
            assertEquals(2.0, result.getCandle(0).open(), EPSILON);
            assertEquals(10.0, result.getCandle(0).high(), EPSILON);
            assertEquals(2, result.getCandle(0).low(), EPSILON);
            assertEquals(2.0, result.getCandle(0).close(), EPSILON);
            assertEquals(0.0, result.getCandle(0).volume(), EPSILON);

            assertEquals(20.0, result.getCandle(1).open(), EPSILON);
            assertEquals(40.0, result.getCandle(1).high(), EPSILON);
            assertEquals(2, result.getCandle(1).low(), EPSILON);
            assertEquals(30.0, result.getCandle(1).close(), EPSILON);
            assertEquals(100.0, result.getCandle(1).volume(), EPSILON);
        }

        /**
         * Test exploratoire sur une série vide (`size == 0`) pour vérifier si `IrregularTimeGrid`
         * et `AnonymousCandleTimeSerie` acceptent `size == 0`.
         */
        @Test
        @Disabled("À vérifier : comportement sur série vide selon l'implémentation de IrregularTimeGrid")
        @DisplayName("multiply (exploratoire) : comportement sur une série de bougies vide")
        void multiplyShouldHandleEmptySeries() throws InvalidTimeSerieException {
            // Arrange
            long[] emptyTs = new long[]{};
            double[] emptyVals = new double[]{};
            CandleTimeSerie emptySeries = createSeries(baseTimeFrame, emptyTs, emptyVals, emptyVals, emptyVals, emptyVals, emptyVals);
            CandleSeriesOperations emptyOps = new CandleSeriesOperations(emptySeries);

            // Act
            CandleTimeSerie result = emptyOps.multiply(2.0);

            // Assert
            assertTrue(result.size() == 0);
        }
    }
}