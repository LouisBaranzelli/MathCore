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
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Vérifie l'occupation et la libération des entreprises, sur des paires. */
@DisplayName("Un seul deal par entreprise")
class OneDealPerCompanyTest {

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

    private static OpenPosition<PairTradingCalibration> pair(Instrument dependent, Instrument hedge) {
        return new OpenPosition<>("p", "s", Side.LONG,
                List.of(new FilledLeg(dependent, Side.LONG, 1.0, candle(dependent)), new FilledLeg(hedge, Side.SHORT, 2.0, candle(hedge))),
                0L, new PairTradingCalibration(dependent, hedge, TimeFrame.D, 0.0, 2.0, 1.0, 5.0, 0L, 0.8));
    }

    private static Candle candle(Instrument instrument) {
        return Candle.ofPrice(instrument, 0L, 100, 100, 100, 100, 0);
    }
}
