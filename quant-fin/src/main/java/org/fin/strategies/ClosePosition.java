package org.fin.strategies;

import org.fin.candles.Candle;
import org.fin.instruments.Instrument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Position clôturée : la position d'origine et l'exécution de sa sortie. Conservée par le {@link StrategyBook}
 * comme matière première des statistiques. Clôture totale uniquement : sens et quantités sont ceux de l'entrée.
 *
 * @param position position d'origine, avec ses jambes d'entrée et sa calibration
 * @param exits    bougie d'exécution de la sortie, pour chaque instrument des jambes de {@code position}
 * @param exitTime instant de sortie, en secondes epoch, ≥ {@code position.entryTime()}
 * @param reason   motif de la sortie
 */
public record ClosePosition<C extends Calibration>(OpenPosition<C> position,
                                                   Map<Instrument, Candle> exits,
                                                   long exitTime,
                                                   ExitReason reason) {

    private static final Logger log = LoggerFactory.getLogger(ClosePosition.class);
    private static final String LOG_TAG = "[CLOSE POSITION]";

    public ClosePosition {
        Objects.requireNonNull(position, "position must not be null");
        Objects.requireNonNull(reason, "reason must not be null");
        exits = Map.copyOf(Objects.requireNonNull(exits, "exits must not be null"));
        Set<Instrument> expected = position.legs().stream().map(FilledLeg::instrument).collect(Collectors.toSet());
        if (!expected.equals(exits.keySet())) {
            log.error("{} invalidArgument reason=exitsInconsistentWithLegs expected={} actual={}", LOG_TAG, expected, exits.keySet());
            throw new IllegalArgumentException("exits must cover exactly the instruments of the position legs");
        }
        if (exitTime < position.entryTime()) {
            log.error("{} invalidArgument reason=exitBeforeEntry entryTime={} exitTime={}", LOG_TAG, position.entryTime(), exitTime);
            throw new IllegalArgumentException("exitTime must not be before entryTime");
        }
    }

    /**
     * Variation de {@code leg} entre l'entrée et la sortie, en fraction du prix d'entrée (0,02 = +2 %), positive si la
     * jambe gagne : une jambe SHORT gagne quand le prix baisse. Prix : clôtures des bougies d'exécution, hors frais.
     *
     * @param leg jambe de {@code position}
     */
    public double legReturn(FilledLeg leg) {
        double entry = leg.entry().close();
        double variation = (exits.get(leg.instrument()).close() - entry) / entry;
        return leg.side() == Side.LONG ? variation : -variation;
    }

    /**
     * Gain du deal, en fraction du montant investi à l'entrée, toutes jambes comprises (0,02 = +2 %) : moyenne des
     * {@link #legReturn} pondérée par {@link OpenPosition#entryShare}. Hors frais ; la variation du taux de change
     * pendant le deal est ignorée.
     */
    public double dealReturn() {
        return position.legs().stream().mapToDouble(leg -> position.entryShare(leg) * legReturn(leg)).sum();
    }
}
