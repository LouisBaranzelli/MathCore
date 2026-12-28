package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.instruments.CountryIndex;
import org.fin.instruments.Indicator;
import org.fin.instruments.Instrument;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.timeserie.TimeFrame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests de {@link ClosePosition} : cohérence de la sortie avec la position d'origine (entrée à l'instant 100). */
@DisplayName("Position clôturée")
class ClosePositionTest {

    private static final long ENTRY_TIME = 100L;
    private static final Candle EXIT = Candle.randomCandle(200L);
    private static final Map<Instrument, Candle> EXITS = Map.of(Indicator.VIX, EXIT, Indicator.DXY, EXIT);
    private static final OpenPosition<PairTradingCalibration> POSITION = new OpenPosition<>("p", "s", Side.LONG,
            List.of(new FilledLeg(Indicator.VIX, Side.LONG, 1.0, Candle.randomCandle(ENTRY_TIME)),
                    new FilledLeg(Indicator.DXY, Side.SHORT, 2.0, Candle.randomCandle(ENTRY_TIME))),
            ENTRY_TIME, new PairTradingCalibration(Indicator.VIX, Indicator.DXY, TimeFrame.D, 0.0, 2.0, 1.0, 5.0, 0L, 0.8));

    private static ClosePosition<PairTradingCalibration> close(Map<Instrument, Candle> exits, long exitTime) {
        return new ClosePosition<>(POSITION, exits, exitTime, ExitReason.INVALIDATED);
    }

    /** Cas limite : entrée et sortie au même instant. */
    @Test
    @DisplayName("Accepte une sortie à l'instant d'entrée")
    void shouldAcceptExitAtEntryTime() {
        assertEquals(ENTRY_TIME, close(EXITS, ENTRY_TIME).exitTime());
    }

    @Test
    @DisplayName("Refuse une sortie avant l'entrée")
    void shouldRejectExitBeforeEntry() {
        assertThrows(IllegalArgumentException.class, () -> close(EXITS, ENTRY_TIME - 1));
    }

    @Test
    @DisplayName("Refuse une sortie à qui il manque une jambe")
    void shouldRejectMissingExit() {
        assertThrows(IllegalArgumentException.class, () -> close(Map.of(Indicator.VIX, EXIT), 200L));
    }

    @Test
    @DisplayName("Refuse la sortie d'un instrument absent de la position")
    void shouldRejectUnknownInstrument() {
        Map<Instrument, Candle> exits = Map.of(Indicator.VIX, EXIT, Indicator.DXY, EXIT, CountryIndex.CAC40, EXIT);

        assertThrows(IllegalArgumentException.class, () -> close(exits, 200L));
    }

    @Test
    @DisplayName("Copie défensivement les bougies de sortie")
    void shouldCopyExits() {
        Map<Instrument, Candle> exits = new HashMap<>(EXITS);
        ClosePosition<PairTradingCalibration> closed = close(exits, 200L);

        exits.clear();

        assertEquals(EXITS, closed.exits());
    }

    @ParameterizedTest(name = "{0} de 100 à {1} : {2}")
    @CsvSource({"LONG, 110, 0.10", "LONG, 90, -0.10", "SHORT, 110, -0.10", "SHORT, 90, 0.10", "SHORT, 100, 0"})
    @DisplayName("La variation d'une jambe est positive quand elle gagne, à l'achat comme à la vente à découvert")
    void shouldSignLegReturnBySide(Side side, double exitPrice, double expected) {
        // VIX est la jambe dependent : son sens est celui de la position ; DXY prend le sens opposé.
        FilledLeg leg = new FilledLeg(Indicator.VIX, side, 1.0, flat(100));
        Side opposite = side == Side.LONG ? Side.SHORT : Side.LONG;
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", side,
                List.of(leg, new FilledLeg(Indicator.DXY, opposite, 2.0, flat(100))), ENTRY_TIME, POSITION.calibration());

        ClosePosition<PairTradingCalibration> closed = new ClosePosition<>(position,
                Map.of(Indicator.VIX, flat(exitPrice), Indicator.DXY, flat(100)), 200L, ExitReason.SELL_PRESSURE);

        assertEquals(expected, closed.legReturn(leg), 1e-12);
    }

    /** VIX acheté gagne 10 %, DXY vendu perd 5 % : +2,5 %, malgré des quantités et des prix différents. */
    @Test
    @DisplayName("Le gain du deal est la moyenne simple des gains des jambes")
    void shouldAverageLegReturns() {
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", Side.LONG,
                List.of(new FilledLeg(Indicator.VIX, Side.LONG, 1.0, flat(100)),
                        new FilledLeg(Indicator.DXY, Side.SHORT, 2.0, flat(200))), ENTRY_TIME, POSITION.calibration());

        ClosePosition<PairTradingCalibration> closed = new ClosePosition<>(position,
                Map.of(Indicator.VIX, flat(110), Indicator.DXY, flat(210)), 200L, ExitReason.SELL_PRESSURE);

        assertEquals(0.025, closed.dealReturn(), 1e-12);
    }

    private static Candle flat(double price) {
        return Candle.ofPrice(Indicator.VIX, ENTRY_TIME, price, price, price, price, 0);
    }

    @Test
    @DisplayName("Rejette une position, des sorties ou un motif nuls")
    void shouldRejectNullArguments() {
        assertThrows(NullPointerException.class, () -> new ClosePosition<>(null, EXITS, 200L, ExitReason.INVALIDATED));
        assertThrows(NullPointerException.class, () -> new ClosePosition<>(POSITION, null, 200L, ExitReason.INVALIDATED));
        assertThrows(NullPointerException.class, () -> new ClosePosition<>(POSITION, EXITS, 200L, null));
    }
}
