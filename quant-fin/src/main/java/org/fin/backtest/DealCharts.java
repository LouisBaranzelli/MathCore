package org.fin.backtest;

import org.fin.calendar.CandleTimestamps;
import org.fin.candles.CandleTimeSerie;
import org.fin.candles.SliceCompositeCandleTimeSerie;
import org.fin.chart.CandleChart;
import org.fin.chart.CandleLabel;
import org.fin.context.DataContext;
import org.fin.instruments.Instrument;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.Side;
import org.series.TimeTools;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Enregistre un graphique par position clôturée, pour revoir le déroulé des deals après un backtest. Une position à
 * plusieurs jambes donne une seule image, avec un panneau par instrument.
 * <p>
 * Les graphiques montrent des bougies postérieures à la sortie, inconnues au moment de la décision : à n'utiliser
 * qu'une fois la stratégie exécutée.
 */
public final class DealCharts {

    /** Nombre de bougies montrées avant l'entrée et après la sortie, dans la limite des données chargées. */
    static final int MARGIN = 20;

    private static final Logger log = LoggerFactory.getLogger(DealCharts.class);
    private static final String LOG_TAG = "[DEAL CHARTS]";
    private static final DateTimeFormatter FOLDER_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private DealCharts() {
    }

    /**
     * Crée dans {@code root} un dossier daté de l'exécution (heure locale) et y enregistre un PNG par deal, nommé
     * {@code stratégie_dateEntrée_instruments.png}.
     *
     * @param context contexte complet du backtest, qui contient les bougies d'entrée et de sortie des deals
     * @return dossier créé, vide s'il n'y a aucun deal
     */
    public static Path save(Path root, List<? extends ClosePosition<?>> deals, DataContext context,
                            TimeFrame timeFrame) throws IOException {
        Objects.requireNonNull(root, "root must not be null");
        log.trace("{} saveStart root={} deals={}", LOG_TAG, root, deals.size());
        Path folder = Files.createDirectories(root.resolve(LocalDateTime.now().format(FOLDER_FORMAT)));
        for (ClosePosition<?> deal : deals) {
            String instruments = deal.position().legs().stream()
                    .map(leg -> leg.instrument().getLabel()).collect(Collectors.joining("_"));
            String name = fileName(deal.position().strategyId() + "_" + entryDate(deal, timeFrame) + "_" + instruments);
            chart(deal, context, timeFrame).save(freeFile(folder, name));
        }
        log.info("{} saveCompleted folder={} deals={}", LOG_TAG, folder, deals.size());
        return folder;
    }

    static CandleChart chart(ClosePosition<?> deal, DataContext context, TimeFrame timeFrame) {
        CandleChart chart = new CandleChart(deal.position().strategyId() + " " + deal.position().direction() + ", sortie " + deal.reason());
        for (FilledLeg leg : deal.position().legs()) {
            // Les flèches se posent sur les bougies d'exécution, pas sur l'instant de décision, qui les suit.
            long entry = leg.entry().timestamp();
            long exit = deal.exits().get(leg.instrument()).timestamp();
            List<CandleLabel> labels = leg.side() == Side.LONG
                    ? List.of(CandleLabel.buy(entry), CandleLabel.sell(exit))
                    : List.of(CandleLabel.sell(entry), CandleLabel.buy(exit));
            chart.add(window(context, leg.instrument(), timeFrame, entry, exit), labels);
        }
        return chart;
    }

    private static CandleTimeSerie window(DataContext context, Instrument instrument, TimeFrame timeFrame, long entry, long exit) {
        TimeGrid grid = context.getTimeGrid(timeFrame).grid();
        int first = Math.max(0, grid.floorIndex(entry) - MARGIN);
        int last = Math.min(grid.size() - 1, grid.floorIndex(exit) + MARGIN);
        return new SliceCompositeCandleTimeSerie(context.getCandleTimeSerie(instrument, timeFrame),
                grid.getTimeStamp(first), grid.getTimeStamp(last));
    }

    private static String entryDate(ClosePosition<?> deal, TimeFrame timeFrame) {
        FilledLeg leg = deal.position().legs().getFirst();
        ZoneId zone = CandleTimestamps.readingZone(timeFrame, leg.instrument().getZoneIdEnum().getZoneId());
        return TimeTools.fromLongToZonedDateTime(leg.entry().timestamp(), zone)
                .format(DateTimeFormatter.ofPattern(timeFrame.getStringFormat()));
    }

    /** Nom valable sur tout système : sans accent, et sans espace ni caractère interdit par Windows (dont « : »). */
    static String fileName(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9._-]+", "-");
    }

    /** Deux deals peuvent porter le même nom : le second est numéroté plutôt que d'écraser le premier. */
    private static Path freeFile(Path folder, String name) {
        Path file = folder.resolve(name + ".png");
        for (int i = 2; Files.exists(file); i++) {
            file = folder.resolve(name + "_" + i + ".png");
        }
        return file;
    }
}
