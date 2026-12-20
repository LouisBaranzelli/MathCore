package org.fin.definitions.spread;

import org.fin.definitions.candles.AnonymousCandleTimeSerie;
import org.fin.definitions.candles.CandleTimeSerie;
import org.junit.jupiter.api.BeforeEach;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.ImmutableDoubleTimeSerie;
import org.series.timeserie.TimeFrame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests unitaires de {@link HedgeSpread} : formules ponctuelles (value, zScore)
 * et série calculée sur les clôtures.
 *
 * Zones non couvertes : séries vides, prix NaN ou infinis (propagés sans contrôle dans value).
 */
@DisplayName("Spread couvert (HedgeSpread)")
class HedgeSpreadTest {

    private static final double EPSILON = 1e-12;

    private long[] timestamps;
    private CandleTimeSerie y;
    private CandleTimeSerie x;

    /**
     * Deux séries synchronisées : clôtures y = {104, 108}, x = {82, 86}.
     */
    @BeforeEach
    void setUp() throws InvalidTimeSerieException {
        timestamps = new long[]{1_700_000_000_000L, 1_700_086_400_000L};
        y = closeSeries(TimeFrame.D, timestamps, new double[]{104.0, 108.0});
        x = closeSeries(TimeFrame.D, timestamps, new double[]{82.0, 86.0});
    }

    /**
     * Construit une série de bougies dont seules les clôtures importent (OHLC identiques).
     */
    private CandleTimeSerie closeSeries(TimeFrame timeFrame, long[] ts, double[] close)
            throws InvalidTimeSerieException {
        TimeGrid grid = new IrregularTimeGrid(ts);
        double[] volume = new double[close.length];
        return new AnonymousCandleTimeSerie(
                timeFrame,
                new ImmutableDoubleTimeSerie(grid, close),
                new ImmutableDoubleTimeSerie(grid, close),
                new ImmutableDoubleTimeSerie(grid, close),
                new ImmutableDoubleTimeSerie(grid, close),
                new ImmutableDoubleTimeSerie(grid, volume)
        );
    }

    @Nested
    @DisplayName("Valeur ponctuelle")
    class ValueTest {

        /**
         * s = y − alpha − beta·x sur quelques combinaisons, beta nul et négatif compris.
         */
        @ParameterizedTest(name = "y={0} x={1} alpha={2} beta={3} -> {4}")
        @CsvSource({
                "100, 50, 0, 2, 0",
                "104, 51, 0, 2, 2",
                "104, 82, 1, 1.5, -20",
                "10, 5, 0, 0, 10",
                "10, 5, 0, -1, 15"
        })
        @DisplayName("Calcule y − alpha − beta·x")
        void valueShouldApplyFormula(double yPrice, double xPrice, double alpha, double beta, double expected) {
            assertEquals(expected, HedgeSpread.value(yPrice, xPrice, alpha, beta), EPSILON);
        }

        /**
         * La variation du spread égale le P&L d'une position long 1 y / short beta x.
         */
        @Test
        @DisplayName("La variation du spread égale le P&L de la position couverte")
        void spreadChangeShouldEqualHedgedPnl() {
            double beta = 2.0;
            double pnl = (104.0 - 100.0) - beta * (51.0 - 50.0);

            double change = HedgeSpread.value(104.0, 51.0, 0.0, beta) - HedgeSpread.value(100.0, 50.0, 0.0, beta);

            assertEquals(pnl, change, EPSILON);
        }
    }

    @Nested
    @DisplayName("Z-score")
    class ZScoreTest {

        @Test
        @DisplayName("Divise le spread par sigma")
        void zScoreShouldDivideSpreadBySigma() {
            assertEquals(-2.0, HedgeSpread.zScore(96.0, 50.0, 0.0, 2.0, 2.0), EPSILON);
        }

        @ParameterizedTest(name = "sigma = {0}")
        @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
        @DisplayName("Rejette un sigma nul, négatif, NaN ou infini")
        void zScoreShouldRejectInvalidSigma(double sigma) {
            assertThrows(IllegalArgumentException.class, () -> HedgeSpread.zScore(100.0, 50.0, 0.0, 2.0, sigma));
        }
    }

    @Nested
    @DisplayName("Série de spread")
    class SeriesTest {

        @Test
        @DisplayName("Applique value à chaque clôture")
        void seriesShouldApplyValueOnCloses() throws InvalidTimeSerieException {
            DoubleTimeSerie spread = HedgeSpread.series(y, x, 1.0, 1.5);

            assertEquals(104.0 - 1.0 - 1.5 * 82.0, spread.getValue(0), EPSILON);
            assertEquals(108.0 - 1.0 - 1.5 * 86.0, spread.getValue(1), EPSILON);
        }

        @Test
        @DisplayName("Conserve la taille et les timestamps")
        void seriesShouldKeepTimestamps() throws InvalidTimeSerieException {
            DoubleTimeSerie spread = HedgeSpread.series(y, x, 0.0, 1.0);

            assertEquals(2, spread.size());
            assertEquals(timestamps[0], spread.getTimestamp(0));
            assertEquals(timestamps[1], spread.getTimestamp(1));
        }

        @Test
        @DisplayName("Lève NullPointerException si y est nulle")
        void seriesShouldRejectNullY() {
            assertThrows(NullPointerException.class, () -> HedgeSpread.series(null, x, 0.0, 1.0));
        }

        @Test
        @DisplayName("Lève NullPointerException si x est nulle")
        void seriesShouldRejectNullX() {
            assertThrows(NullPointerException.class, () -> HedgeSpread.series(y, null, 0.0, 1.0));
        }

        @ParameterizedTest(name = "alpha={0} beta={1}")
        @CsvSource({"NaN, 1", "0, NaN", "Infinity, 1", "0, -Infinity"})
        @DisplayName("Rejette un alpha ou un beta non fini")
        void seriesShouldRejectNonFiniteCoefficients(double alpha, double beta) {
            assertThrows(IllegalArgumentException.class, () -> HedgeSpread.series(y, x, alpha, beta));
        }

        @Test
        @DisplayName("Lève IllegalArgumentException si les tailles diffèrent")
        void seriesShouldRejectSizeMismatch() throws InvalidTimeSerieException {
            CandleTimeSerie smaller = closeSeries(TimeFrame.D, new long[]{timestamps[0]}, new double[]{82.0});

            assertThrows(IllegalArgumentException.class, () -> HedgeSpread.series(y, smaller, 0.0, 1.0));
        }

        @Test
        @DisplayName("Lève IllegalArgumentException si les timeframes diffèrent")
        void seriesShouldRejectTimeFrameMismatch() throws InvalidTimeSerieException {
            CandleTimeSerie otherTimeFrame = closeSeries(TimeFrame.MI5, timestamps, new double[]{82.0, 86.0});

            assertThrows(IllegalArgumentException.class, () -> HedgeSpread.series(y, otherTimeFrame, 0.0, 1.0));
        }

        @Test
        @DisplayName("Lève IllegalArgumentException si les timestamps ne sont pas synchronisés")
        void seriesShouldRejectUnsynchronizedTimestamps() throws InvalidTimeSerieException {
            CandleTimeSerie unsynced = closeSeries(TimeFrame.D,
                    new long[]{timestamps[0], timestamps[1] + 5_000L}, new double[]{82.0, 86.0});

            assertThrows(IllegalArgumentException.class, () -> HedgeSpread.series(y, unsynced, 0.0, 1.0));
        }
    }

    @Nested
    @DisplayName("Vecteurs alignés")
    class ValuesTest {

        private final Vector yPrices = new ArrayVector(new double[]{100.0, 104.0, 98.0});
        private final Vector xPrices = new ArrayVector(new double[]{50.0, 51.0, 49.0});

        /** s = y − 2 − 1,9·x : 100 − 2 − 95 = 3 ; 104 − 2 − 96,9 = 5,1 ; 98 − 2 − 93,1 = 2,9. */
        @Test
        @DisplayName("Applique la formule du spread à chaque indice")
        void valuesShouldApplyFormulaPointwise() {
            Vector spread = HedgeSpread.values(yPrices, xPrices, 2.0, 1.9);

            assertEquals(3, spread.size());
            assertEquals(3.0, spread.getValue(0), 1e-12);
            assertEquals(5.1, spread.getValue(1), 1e-12);
            assertEquals(2.9, spread.getValue(2), 1e-12);
        }

        @Test
        @DisplayName("Lève IllegalArgumentException si les tailles diffèrent")
        void valuesShouldRejectSizeMismatch() {
            Vector shorter = new ArrayVector(new double[]{50.0, 51.0});

            assertThrows(IllegalArgumentException.class, () -> HedgeSpread.values(yPrices, shorter, 0.0, 1.0));
        }

        @ParameterizedTest(name = "beta = {0}")
        @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY})
        @DisplayName("Lève IllegalArgumentException si un coefficient n'est pas fini")
        void valuesShouldRejectNonFiniteCoefficient(double beta) {
            assertThrows(IllegalArgumentException.class, () -> HedgeSpread.values(yPrices, xPrices, 0.0, beta));
        }

        @Test
        @DisplayName("Lève NullPointerException si un vecteur est nul")
        void valuesShouldRejectNullVector() {
            assertThrows(NullPointerException.class, () -> HedgeSpread.values(yPrices, null, 0.0, 1.0));
        }
    }
}
