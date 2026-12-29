package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.instruments.Indicator;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.timeserie.TimeFrame;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests des jambes et des positions multi-jambes. */
@DisplayName("Positions et jambes")
class OpenPositionTest {

    private static final PairTradingCalibration CALIBRATION =
            new PairTradingCalibration(Indicator.VIX, Indicator.DXY, TimeFrame.D, 0.0, 2.0, 1.0, 5.0, 0L, 0.8);

    private static FilledLeg leg(Indicator instrument, Side side) {
        return new FilledLeg(instrument, side, 1.0, Candle.randomCandle(0L));
    }

    @Test
    @DisplayName("Refuse une position sans jambe")
    void shouldRejectPositionWithoutLeg() {
        assertThrows(IllegalArgumentException.class, () -> new OpenPosition<>("p", "s", Side.LONG, List.of(), 0L, CALIBRATION));
    }

    /** La position copie la liste : une modification ultérieure de la source ne la change pas. */
    @Test
    @DisplayName("Copie défensivement la liste des jambes")
    void shouldCopyLegs() {
        List<FilledLeg> legs = new ArrayList<>(List.of(leg(Indicator.VIX, Side.LONG), leg(Indicator.DXY, Side.SHORT)));
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", Side.LONG, legs, 0L, CALIBRATION);

        legs.clear();

        assertEquals(2, position.legs().size());
    }

    /** β = 2 : LONG spread = VIX LONG, DXY SHORT. */
    @Test
    @DisplayName("Accepte des jambes cohérentes avec la direction, dans n'importe quel ordre")
    void shouldAcceptLegsMatchingDirection() {
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", Side.LONG,
                List.of(leg(Indicator.DXY, Side.SHORT), leg(Indicator.VIX, Side.LONG)), 0L, CALIBRATION);

        assertEquals(Side.LONG, position.direction());
    }

    @Test
    @DisplayName("Refuse des jambes qui contredisent la direction")
    void shouldRejectLegsContradictingDirection() {
        List<FilledLeg> shortSpreadLegs = List.of(leg(Indicator.VIX, Side.SHORT), leg(Indicator.DXY, Side.LONG));

        assertThrows(IllegalArgumentException.class, () -> new OpenPosition<>("p", "s", Side.LONG, shortSpreadLegs, 0L, CALIBRATION));
    }

    @Test
    @DisplayName("Refuse une position à qui il manque une jambe")
    void shouldRejectMissingLeg() {
        assertThrows(IllegalArgumentException.class,
                () -> new OpenPosition<>("p", "s", Side.LONG, List.of(leg(Indicator.VIX, Side.LONG)), 0L, CALIBRATION));
    }

    /** β = 2, mais 3 DXY exécutés : 1 × 100 et 3 × 200, soit 1/7 et 6/7 ; les ratios donneraient 1/5 et 4/5. */
    @Test
    @DisplayName("La part d'une jambe suit la quantité exécutée, pas le ratio de la calibration")
    void shouldComputeEntryShareFromQuantity() {
        FilledLeg vix = new FilledLeg(Indicator.VIX, Side.LONG, 1.0, flat(100));
        FilledLeg dxy = new FilledLeg(Indicator.DXY, Side.SHORT, 3.0, flat(200));

        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", Side.LONG, List.of(vix, dxy), 0L, CALIBRATION);

        assertEquals(1.0 / 7, position.entryShare(vix), 1e-12);
        assertEquals(6.0 / 7, position.entryShare(dxy), 1e-12);
    }

    private static Candle flat(double price) {
        return Candle.ofPrice(Indicator.VIX, 0L, price, price, price, price, 0);
    }

    @ParameterizedTest(name = "ratio = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un ratio de quantité non strictement positif ou non fini")
    void legShouldRejectInvalidQuantityRatio(double quantityRatio) {
        assertThrows(IllegalArgumentException.class, () -> new Leg(Indicator.VIX, Side.LONG, quantityRatio));
    }

    @ParameterizedTest(name = "quantité = {0}")
    @ValueSource(doubles = {0.0, -3.0, Double.NaN})
    @DisplayName("Rejette une quantité exécutée non strictement positive")
    void filledLegShouldRejectInvalidQuantity(double quantity) {
        assertThrows(IllegalArgumentException.class, () -> new FilledLeg(Indicator.VIX, Side.LONG, quantity, Candle.randomCandle(0L)));
    }
}
