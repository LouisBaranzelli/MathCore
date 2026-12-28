package org.fin.backtest;

import org.fin.calendar.CandleTimestamps;
import org.fin.context.DataContext;
import org.fin.strategies.Calibration;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.Strategy;
import org.series.TimeTools;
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
 * Enregistre un graphique par position clôturée, pour revoir le déroulé des deals après un backtest. Le contenu de
 * l'image est choisi par la stratégie, voir {@link Strategy#getGraph}.
 * <p>
 * Les graphiques montrent des bougies postérieures à la sortie, inconnues au moment de la décision : à n'utiliser
 * qu'une fois la stratégie exécutée.
 */
public final class DealCharts {

    private static final Logger log = LoggerFactory.getLogger(DealCharts.class);
    private static final String LOG_TAG = "[DEAL CHARTS]";
    private static final DateTimeFormatter FOLDER_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private DealCharts() {
    }

    /**
     * Crée dans {@code root} un dossier daté de l'exécution (heure locale) et y enregistre un PNG par deal, nommé
     * {@code stratégie_dateEntrée_instruments.png}.
     *
     * @param strategy stratégie qui a produit les deals
     * @param context  contexte complet du backtest, qui contient les bougies d'entrée et de sortie des deals
     * @return dossier créé, vide s'il n'y a aucun deal
     */
    public static <C extends Calibration> Path save(Path root, List<ClosePosition<C>> deals, Strategy<C> strategy,
                                                    DataContext context) throws IOException {
        Objects.requireNonNull(root, "root must not be null");
        log.trace("{} saveStart root={} deals={}", LOG_TAG, root, deals.size());
        Path folder = Files.createDirectories(root.resolve(LocalDateTime.now().format(FOLDER_FORMAT)));
        for (ClosePosition<C> deal : deals) {
            String instruments = deal.position().legs().stream()
                    .map(leg -> leg.instrument().getLabel()).collect(Collectors.joining("_"));
            String name = fileName(deal.position().strategyId() + "_" + entryDate(deal) + "_" + instruments);
            strategy.getGraph(deal, context).save(freeFile(folder, name));
        }
        log.info("{} saveCompleted folder={} deals={}", LOG_TAG, folder, deals.size());
        return folder;
    }

    private static String entryDate(ClosePosition<?> deal) {
        TimeFrame timeFrame = deal.position().calibration().timeFrame();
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
