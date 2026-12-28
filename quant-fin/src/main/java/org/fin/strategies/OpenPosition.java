package org.fin.strategies;

import org.fin.instruments.Instrument;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Position ouverte sur une relation, avec ses jambes exécutées et la calibration figée au screen.
 * Une stratégie à un seul instrument a une seule jambe. Les jambes doivent correspondre, en instruments et en sens,
 * à {@code calibration.legs(direction)} : une position ne peut pas contredire sa propre direction.
 *
 * @param id          identifiant unique de la position
 * @param strategyId  identifiant de la stratégie qui l'a ouverte
 * @param direction   sens de la relation (ex. paire : LONG spread ou SHORT spread), voir {@link Strategy#side}
 * @param legs        jambes exécutées, au moins une, cohérentes avec {@code calibration.legs(direction)}
 * @param entryTime   instant d'entrée, en secondes epoch
 * @param calibration calibration de la relation
 */
public record OpenPosition<C extends Calibration>(String id,
                                                  String strategyId,
                                                  Side direction,
                                                  List<FilledLeg> legs,
                                                  long entryTime,
                                                  C calibration) {

    public OpenPosition {
        Objects.requireNonNull(direction, "direction must not be null");
        Objects.requireNonNull(calibration, "calibration must not be null");
        legs = List.copyOf(Objects.requireNonNull(legs, "legs must not be null"));
        if (legs.isEmpty()) {
            LoggerFactory.getLogger(OpenPosition.class).error("[OPEN POSITION] invalidArgument reason=noLeg");
            throw new IllegalArgumentException("a position needs at least one leg");
        }
        List<Leg> expected = calibration.legs(direction);
        List<String> expectedSides = expected.stream().map(leg -> leg.instrument().getTicker() + ":" + leg.side()).sorted().toList();
        List<String> actualSides = legs.stream().map(leg -> leg.instrument().getTicker() + ":" + leg.side()).sorted().toList();
        if (!expectedSides.equals(actualSides)) {
            LoggerFactory.getLogger(OpenPosition.class).error(
                    "[OPEN POSITION] invalidArgument reason=legsInconsistentWithDirection direction={} expected={} actual={}",
                    direction, expectedSides, actualSides);
            throw new IllegalArgumentException("legs do not match calibration.legs(direction)");
        }
    }

    /**
     * Part de {@code leg} dans le montant investi à l'entrée, entre 0 et 1 : poids × prix d'entrée, rapporté à la somme
     * sur les jambes. Le poids est un nombre d'actions, pas un montant (voir {@link Leg}) : le prix le convertit en
     * argent investi. Une paire se répartit donc selon P(dependent) et |β|·P(hedge). Les poids viennent de
     * {@code calibration}, pas des quantités exécutées, et portent la conversion entre devises : β est estimé sur les
     * prix cotés, donc |β|·P(hedge) est dans l'unité de P(dependent).
     *
     * @param leg jambe de cette position
     */
    public double entryShare(FilledLeg leg) {
        Map<Instrument, Double> weights = calibration.legs(direction).stream().collect(Collectors.toMap(Leg::instrument, Leg::weight));
        double total = legs.stream().mapToDouble(other -> weights.get(other.instrument()) * other.entry().close()).sum();
        return weights.get(leg.instrument()) * leg.entry().close() / total;
    }
}
