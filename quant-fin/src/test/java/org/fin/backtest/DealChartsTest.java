package org.fin.backtest;

import org.fin.candles.Candle;
import org.fin.context.DataContext;
import org.fin.context.SyntheticContexts;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.ExitReason;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.fin.strategies.Side;
import org.fin.strategies.Strategy;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.fin.strategies.pairs.PairTradingStrategy;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.series.timeserie.TimeFrame;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Graphiques des deals d'une paire LONG (achat de TotalEnergies, vente de BNP) sur 100 bougies D synthétiques, qui
 * finissent le vendredi 27/12/2024.
 */
@DisplayName("DealCharts : un graphique par deal clôturé")
class DealChartsTest {

    private static final int SIZE = 100;
    private static final DataContext CONTEXT = SyntheticContexts.cointegrated(Stock.TTE, Stock.BNP, SIZE, 0, 1, 0.8, 1L);
    private static final Strategy<PairTradingCalibration> STRATEGY = new PairTradingStrategy(List.of(Stock.TTE, Stock.BNP));

    @TempDir
    Path root;

    @BeforeAll
    static void headless() {
        System.setProperty("java.awt.headless", "true");
    }

    // La bourse de Paris est fermée les 25 et 26 : la bougie 97 est celle du lundi 23.
    @Test
    @DisplayName("Le PNG porte l'id du deal, la date d'entrée et les instruments, dans un dossier daté de l'exécution")
    void shouldNameFolderAndFile() throws IOException {
        Path folder = DealCharts.save(root, List.of(deal("Pairs-1", 97, 99)), STRATEGY, CONTEXT);

        assertEquals(root, folder.getParent());
        assertTrue(folder.getFileName().toString().matches("\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}"));
        assertEquals(List.of("Pairs-1_2024-12-23_TotalEnergies_BNP-Paribas.png"), files(folder));
    }

    @Test
    @DisplayName("Accents, espaces et caractères interdits par Windows sont retirés du nom")
    void shouldBuildPortableFileName() {
        assertEquals("S_2024-12-24-09-30_L-Oreal", DealCharts.fileName("S_2024-12-24 09:30_L'Oréal"));
    }

    @Test
    @DisplayName("Deux deals de mêmes instruments et date d'entrée donnent deux fichiers")
    void shouldNotOverwriteDealWithSameEntry() throws IOException {
        Path folder = DealCharts.save(root, List.of(deal("Pairs-1", 50, 60), deal("Pairs-2", 50, 70)), STRATEGY, CONTEXT);

        assertEquals(2, files(folder).size());
    }

    @Test
    @DisplayName("Sans deal, le dossier est créé vide")
    void shouldCreateEmptyFolderWithoutDeal() throws IOException {
        assertEquals(List.of(), files(DealCharts.save(root, List.of(), STRATEGY, CONTEXT)));
    }

    /** Deal dont l'entrée et la sortie s'exécutent sur les bougies de ces index. */
    private static ClosePosition<PairTradingCalibration> deal(String id, int entry, int exit) {
        OpenPosition<PairTradingCalibration> position = new OpenPosition<>(id, "Pairs", Side.LONG,
                List.of(new FilledLeg(Stock.TTE, Side.LONG, 1, candle(Stock.TTE, entry)),
                        new FilledLeg(Stock.BNP, Side.SHORT, 1, candle(Stock.BNP, entry))),
                decisionTime(entry), new PairTradingCalibration(Stock.TTE, Stock.BNP, TimeFrame.D, 0.0, 1.0, 1.0, 5.0, 0L, 0.8));
        return new ClosePosition<>(position, Map.of(Stock.TTE, candle(Stock.TTE, exit), Stock.BNP, candle(Stock.BNP, exit)),
                decisionTime(exit), ExitReason.SELL_PRESSURE);
    }

    private static Candle candle(Instrument instrument, int index) {
        return CONTEXT.getCandleTimeSerie(instrument, TimeFrame.D).getCandle(index);
    }

    /** Clôture de la bougie : le lendemain à minuit UTC. */
    private static long decisionTime(int index) {
        return candle(Stock.TTE, index).timestamp() + 86_400;
    }

    private static List<String> files(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }
}
