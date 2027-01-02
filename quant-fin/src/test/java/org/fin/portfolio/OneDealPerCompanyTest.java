package org.fin.portfolio;

import org.fin.candles.Candle;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.ExitReason;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Vérifie l'occupation et la libération des entreprises, et leur pause après un échec, sur des paires. */
@DisplayName("Un seul deal par entreprise")
class OneDealPerCompanyTest {

    private static final long DAY = TimeFrame.D.getDuration().toSeconds();
    /** Instant de sortie des positions clôturées dans les tests de pause. */
    private static final long EXIT = 100 * DAY;

    private WalletManager wallet;

    @BeforeEach
    void setUp() {
        wallet = new OneDealPerCompany();
    }

    @Test
    @DisplayName("Accepte deux paires sans entreprise commune")
    void shouldAcceptDisjointPairs() {
        assertEquals(1, wallet.allocate(pair(Stock.TTE, Stock.BNP)));
        assertEquals(1, wallet.allocate(pair(Stock.AAPL, Stock.GOOG)));
    }

    // BNP est SHORT dans la première paire et LONG dans la seconde
    @Test
    @DisplayName("Refuse une paire dont une entreprise est déjà prise, même dans l'autre sens")
    void shouldRefuseBusyCompany() {
        wallet.allocate(pair(Stock.TTE, Stock.BNP));

        assertEquals(0, wallet.allocate(pair(Stock.BNP, Stock.AAPL)));
    }

    @Test
    @DisplayName("Une paire refusée n'occupe pas son autre entreprise")
    void shouldNotOccupyCompaniesOfRefusedPair() {
        wallet.allocate(pair(Stock.TTE, Stock.BNP));
        wallet.allocate(pair(Stock.BNP, Stock.AAPL));

        assertEquals(1, wallet.allocate(pair(Stock.AAPL, Stock.GOOG)));
    }

    @Test
    @DisplayName("La clôture libère les deux entreprises de la paire, et elles seules")
    void shouldReleaseCompaniesOnClose() {
        OpenPosition<PairTradingCalibration> closed = pair(Stock.TTE, Stock.BNP);
        wallet.allocate(closed);
        wallet.allocate(pair(Stock.AAPL, Stock.GOOG));

        wallet.onClose(new ClosePosition<>(closed, Map.of(Stock.TTE, candle(Stock.TTE), Stock.BNP, candle(Stock.BNP)), 0L, ExitReason.SELL_PRESSURE));

        assertEquals(0, wallet.allocate(pair(Stock.TTE, Stock.AAPL)));
        assertEquals(1, wallet.allocate(pair(Stock.BNP, Stock.TTE)));
    }

    @ParameterizedTest(name = "motif = {0}")
    @EnumSource(value = ExitReason.class, names = {"BREAKDOWN", "DRIFT"})
    @DisplayName("Met les deux entreprises en pause après une rupture ou une dérive, et elles seules")
    void shouldPauseCompaniesAfterFailure(ExitReason reason) {
        openThenClose(wallet, reason);

        assertEquals(0, wallet.allocate(pair(Stock.TTE, Stock.AAPL, EXIT + DAY)));
        assertEquals(0, wallet.allocate(pair(Stock.GOOG, Stock.BNP, EXIT + DAY)));
        assertEquals(1, wallet.allocate(pair(Stock.AAPL, Stock.GOOG, EXIT + DAY)));
    }

    // EXPIRED : calibration trop vieille, pas un échec de la relation
    @ParameterizedTest(name = "motif = {0}")
    @EnumSource(value = ExitReason.class, names = {"SELL_PRESSURE", "EXPIRED"})
    @DisplayName("Aucune pause après une sortie en pression ou une calibration périmée")
    void shouldNotPauseWithoutFailure(ExitReason reason) {
        openThenClose(wallet, reason);

        assertEquals(1, wallet.allocate(pair(Stock.TTE, Stock.BNP, EXIT)));
    }

    @ParameterizedTest(name = "{0} jours après la sortie : {1}")
    @CsvSource({"0, 0", "30, 0", "31, 1"})
    @DisplayName("La pause couvre 30 jours et se termine au 31e")
    void shouldEndPauseAfterDelay(long days, double expected) {
        openThenClose(wallet, ExitReason.BREAKDOWN);

        assertEquals(expected, wallet.allocate(pair(Stock.TTE, Stock.BNP, EXIT + days * DAY)));
    }

    /** Cas de la recherche sur grille : chaque réglage repart du début, avec un wallet neuf. */
    @Test
    @DisplayName("La pause d'un wallet ne bloque pas un autre wallet")
    void shouldNotSharePauseBetweenWallets() {
        openThenClose(wallet, ExitReason.BREAKDOWN);

        assertEquals(1, new OneDealPerCompany().allocate(pair(Stock.TTE, Stock.BNP, EXIT + DAY)));
    }

    /** Ouvre la paire TTE / BNP, puis la clôture à {@link #EXIT}. */
    private static void openThenClose(WalletManager wallet, ExitReason reason) {
        OpenPosition<PairTradingCalibration> position = pair(Stock.TTE, Stock.BNP);
        wallet.allocate(position);
        wallet.onClose(new ClosePosition<>(position, Map.of(Stock.TTE, candle(Stock.TTE), Stock.BNP, candle(Stock.BNP)), EXIT, reason));
    }

    private static OpenPosition<PairTradingCalibration> pair(Instrument dependent, Instrument hedge) {
        return pair(dependent, hedge, 0L);
    }

    private static OpenPosition<PairTradingCalibration> pair(Instrument dependent, Instrument hedge, long entryTime) {
        return new OpenPosition<>("p", "s", Side.LONG,
                List.of(new FilledLeg(dependent, Side.LONG, 1.0, candle(dependent)), new FilledLeg(hedge, Side.SHORT, 2.0, candle(hedge))),
                entryTime, new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, 2.0, 1.0, 5.0, 0L, 0.8));
    }

    private static Candle candle(Instrument instrument) {
        return Candle.ofPrice(instrument, 0L, 100, 100, 100, 100, 0);
    }
}
