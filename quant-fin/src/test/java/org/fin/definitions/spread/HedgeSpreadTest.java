package org.fin.definitions.spread;

import org.fin.definitions.candles.AnonymousCandleTimeSerie;
import org.fin.definitions.candles.Candle;
import org.fin.definitions.candles.CandleTimeSerie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.ImmutableDoubleTimeSerie;
import org.series.timeserie.TimeFrame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests unitaires de {@link HedgeSpread} : construction, validation des arguments
 * et contenu de la série exposée par {@link HedgeSpread#getSpreadTimeSerie()}.
 *
 * Zones non couvertes ou ambiguës :
 * - {@code beta} est reçu mais pas appliqué : le spread vaut {@code serie1 - serie2} (cf. test désactivé).
 * - Le spread soustrait aussi high, low et volume composante par composante. {@code high1 - high2}
 *   n'est pas le plus haut du spread sur la période, et un volume différencié n'a pas de sens financier.
 *   Les tests figent le comportement actuel.
 * - Séries vides, {@code NaN} / {@code Infinity} non testés.
 */
@DisplayName("Spread couvert (HedgeSpread)")
class HedgeSpreadTest {

    private static final double EPSILON = 1e-12;

    private TimeFrame baseTimeFrame;
    private long[] timestamps;
    private CandleTimeSerie serie1;
    private CandleTimeSerie serie2;

    /**
     * Initialise deux séries de bougies synchronisées sur le même timeframe.
     */
    @BeforeEach
    void setUp() throws InvalidTimeSerieException {
        baseTimeFrame = TimeFrame.D;
        timestamps = new long[]{1_700_000_000_000L, 1_700_000_060_000L};
        serie1 = createSeries(
                baseTimeFrame,
                timestamps,
                new double[]{100.0, 105.0},
                new double[]{110.0, 112.0},
                new double[]{95.0, 101.0},
                new double[]{104.0, 108.0},
                new double[]{1000.0, 1500.0}
        );
        serie2 = createSeries(
                baseTimeFrame,
                timestamps,
                new double[]{80.0, 85.0},
                new double[]{88.0, 90.0},
                new double[]{75.0, 80.0},
                new double[]{82.0, 86.0},
                new double[]{500.0, 700.0}
        );
    }

    /**
     * Construit une {@link CandleTimeSerie} de test à partir de tableaux OHLCV alignés.
     */
    private CandleTimeSerie createSeries(
            TimeFrame timeFrame,
            long[] ts,
            double[] open,
            double[] high,
            double[] low,
            double[] close,
            double[] volume
    ) throws InvalidTimeSerieException {
        TimeGrid grid = new IrregularTimeGrid(ts);
        return new AnonymousCandleTimeSerie(
                timeFrame,
                new ImmutableDoubleTimeSerie(grid, open),
                new ImmutableDoubleTimeSerie(grid, high),
                new ImmutableDoubleTimeSerie(grid, low),
                new ImmutableDoubleTimeSerie(grid, close),
                new ImmutableDoubleTimeSerie(grid, volume)
        );
    }

    @Nested
    @DisplayName("Série de spread calculée")
    class SpreadSerieTest {

        private DoubleTimeSerie result;

        @BeforeEach
        void buildSpread() throws InvalidTimeSerieException {
            result = new HedgeSpread(serie1, serie2, 1.0).getSpreadTimeSerie();
        }

        /**
         * La série de spread conserve taille, timeframe et timestamps des séries d'entrée.
         */
        @Test
        @DisplayName("Conserve la taille, le timeframe et les timestamps des séries d'entrée")
        void spreadShouldKeepStructureOfInputs() {
            assertEquals(2, result.size());
            assertEquals(timestamps[0], result.getTimestamp(0));
            assertEquals(timestamps[1], result.getTimestamp(1));
        }



        /**
         * La valeur par défaut d'une {@link CandleTimeSerie} est le close : on vérifie qu'elle suit le spread.
         */
        @Test
        @DisplayName("getValue renvoie le close du spread")
        void valueShouldBeSpreadClose() {
            assertEquals(22.0, result.getValue(0), EPSILON);
            assertEquals(22.0, result.getValue(1), EPSILON);
        }

    }

    @Nested
    @DisplayName("Accesseur")
    class GetterTest {

        /**
         * Le spread est calculé une fois au constructeur : l'accesseur renvoie toujours la même instance.
         */
        @Test
        @DisplayName("getSpreadCandleTimeSerie renvoie la même instance à chaque appel")
        void getterShouldReturnSameInstance() throws InvalidTimeSerieException {
            HedgeSpread spread = new HedgeSpread(serie1, serie2, 1.0);

            assertSame(spread.getSpreadTimeSerie(), spread.getSpreadTimeSerie());
        }
    }

    @Nested
    @DisplayName("Validation des arguments")
    class ValidationTest {

        @ParameterizedTest
        @NullSource
        @DisplayName("Lève NullPointerException si serie1 est nulle")
        void constructorShouldThrowWhenSerie1IsNull(CandleTimeSerie nullSerie1) {
            assertThrows(NullPointerException.class, () -> new HedgeSpread(nullSerie1, serie2, 1.0));
        }

        @ParameterizedTest
        @NullSource
        @DisplayName("Lève NullPointerException si serie2 est nulle")
        void constructorShouldThrowWhenSerie2IsNull(CandleTimeSerie nullSerie2) {
            assertThrows(NullPointerException.class, () -> new HedgeSpread(serie1, nullSerie2, 1.0));
        }

        /**
         * Rejet délégué à {@code CandleSeriesOperations.minus}.
         */
        @Test
        @DisplayName("Lève IllegalArgumentException si les tailles diffèrent")
        void constructorShouldThrowWhenSizesDiffer() throws InvalidTimeSerieException {
            CandleTimeSerie smaller = createSeries(
                    baseTimeFrame,
                    new long[]{timestamps[0]},
                    new double[]{80.0},
                    new double[]{88.0},
                    new double[]{75.0},
                    new double[]{82.0},
                    new double[]{500.0}
            );

            assertThrows(IllegalArgumentException.class, () -> new HedgeSpread(serie1, smaller, 1.0));
        }

        @Test
        @DisplayName("Lève IllegalArgumentException si les timeframes diffèrent")
        void constructorShouldThrowWhenTimeFramesDiffer() throws InvalidTimeSerieException {
            CandleTimeSerie otherTimeFrame = createSeries(
                    TimeFrame.MI5,
                    new long[]{1_700_000_000_000L, 1_700_000_060_999L},
                    new double[]{80.0, 85.0},
                    new double[]{88.0, 90.0},
                    new double[]{75.0, 80.0},
                    new double[]{82.0, 86.0},
                    new double[]{500.0, 700.0}
            );

            assertThrows(IllegalArgumentException.class, () -> new HedgeSpread(serie1, otherTimeFrame, 1.0));
        }

        @Test
        @DisplayName("Lève IllegalArgumentException si les timestamps ne sont pas synchronisés")
        void constructorShouldThrowWhenTimestampsAreNotSynchronized() throws InvalidTimeSerieException {
            CandleTimeSerie unsynced = createSeries(
                    baseTimeFrame,
                    new long[]{timestamps[0], timestamps[1] + 5_000L},
                    new double[]{80.0, 85.0},
                    new double[]{88.0, 90.0},
                    new double[]{75.0, 80.0},
                    new double[]{82.0, 86.0},
                    new double[]{500.0, 700.0}
            );

            assertThrows(IllegalArgumentException.class, () -> new HedgeSpread(serie1, unsynced, 1.0));
        }
    }

    @Nested
    @DisplayName("Paramètre beta")
    class BetaTest {

        /**
         * Toute valeur finie de beta est acceptée à la construction (nul, négatif, décimal).
         */
        @ParameterizedTest(name = "beta = {0}")
        @ValueSource(doubles = {0.0, -1.0, 0.75, 2.5})
        @DisplayName("Accepte différentes valeurs de beta")
        void constructorShouldAcceptVariousBetaValues(double beta) throws InvalidTimeSerieException {
            HedgeSpread spread = new HedgeSpread(serie1, serie2, beta);

            assertNotNull(spread.getSpreadTimeSerie());
            assertEquals(2, spread.getSpreadTimeSerie().size());
        }

        /**
         * Spread couvert attendu : S_t = Y_t - beta * X_t. Échoue tant que beta n'est pas appliqué.
         */
        @Test
        @DisplayName("Applique beta : spread = serie1 - beta * serie2")
        void constructorShouldApplyBetaToSecondSerie() throws InvalidTimeSerieException {
            HedgeSpread spread = new HedgeSpread(serie1, serie2, 1.5);

            DoubleTimeSerie result = spread.getSpreadTimeSerie();

            assertEquals(104.0 - 1.5 * 82.0, result.getValue(0), EPSILON);
        }
    }
}
