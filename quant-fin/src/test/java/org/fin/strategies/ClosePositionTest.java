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
import java.util.stream.Collectors;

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

    /**
     * VIX passe de 100 à 110, DXY de 200 à 210. Avec |beta| = 2, 100 sur VIX et 2 × 200 sur DXY, soit 20 % et 80 % :
     * LONG = 0,2 × 10 % − 0,8 × 5 % = −2 %, alors que la moyenne simple donnerait +2,5 %.
     */
    @ParameterizedTest(name = "beta={0} {1} : {2}")
    @CsvSource({"2, LONG, -0.02", "2, SHORT, 0.02", "-2, LONG, 0.06", "0, LONG, 0.10"})
    @DisplayName("Le gain du deal pondère les jambes par la quantité exécutée et le prix d'entrée")
    void shouldWeightDealReturnByQuantity(double beta, Side direction, double expected) {
        assertEquals(expected, deal(beta, direction, 100, 110).dealReturn(), 1e-12);
    }

    /** En pence, les prix de VIX et beta sont tous deux multipliés par 100. */
    @Test
    @DisplayName("Le gain du deal ne dépend pas de l'unité de cotation d'une jambe")
    void shouldNotDependOnQuotationUnit() {
        assertEquals(deal(2, Side.LONG, 100, 110).dealReturn(), deal(200, Side.LONG, 10_000, 11_000).dealReturn(), 1e-12);
    }

    /** VIX contre DXY, qui passe de 200 à 210 ; quantités égales aux ratios de la calibration, comme dans le backtest. */
    private static ClosePosition<PairTradingCalibration> deal(double beta, Side direction, double entryPrice, double exitPrice) {
        PairTradingCalibration calibration = new PairTradingCalibration(Indicator.VIX, Indicator.DXY, TimeFrame.D, 0.0, beta, 1.0, 5.0, 0L, 0.8);
        Map<Instrument, Candle> entries = Map.of(Indicator.VIX, flat(entryPrice), Indicator.DXY, flat(200));
        Map<Instrument, Candle> exits = Map.of(Indicator.VIX, flat(exitPrice), Indicator.DXY, flat(210));
        List<FilledLeg> legs = calibration.legs(direction).stream()
                .map(leg -> new FilledLeg(leg.instrument(), leg.side(), leg.quantityRatio(), entries.get(leg.instrument())))
                .toList();
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>("p", "s", direction, legs, ENTRY_TIME, calibration);
        return new ClosePosition<>(position, legs.stream().map(FilledLeg::instrument).collect(Collectors.toMap(leg -> leg, exits::get)),
                200L, ExitReason.SELL_PRESSURE);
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
