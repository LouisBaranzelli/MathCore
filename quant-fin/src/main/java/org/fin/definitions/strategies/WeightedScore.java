package org.fin.definitions.strategies;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Agrégation de scores partiels dans [0, 1] par moyenne géométrique pondérée :
 * <pre>
 * G = Π sᵢ^wᵢ = exp(Σ wᵢ·ln sᵢ),   poids normalisés (Σ wᵢ = 1)
 * </pre>
 * Garde l'échelle (des composantes à 0,8 donnent 0,8) sans compensation : une composante faible
 * tire fortement le score vers le bas, une composante nulle (de poids non nul) l'annule.
 */
public final class WeightedScore {

    private static final Logger log = LoggerFactory.getLogger(WeightedScore.class);
    private static final String LOG_TAG = "[WEIGHTED SCORE]";

    private WeightedScore() {
    }

    /**
     * Composante nommée d'un score.
     *
     * @param name   nom, pour les logs (quelle composante a fait chuter le score)
     * @param weight poids, ≥ 0 et fini ; normalisé par la somme des poids
     * @param value  score partiel dans [0, 1]
     */
    public record Component(String name, double weight, double value) {

        public Component {
            if (name == null) {
                log.error("{} invalidArgument reason=nullName", LOG_TAG);
                throw new NullPointerException("name must not be null");
            }
            if (!(weight >= 0) || Double.isInfinite(weight)) {
                log.error("{} invalidArgument reason=invalidWeight name={} weight={}", LOG_TAG, name, weight);
                throw new IllegalArgumentException("weight must be non-negative and finite");
            }
            if (!(value >= 0 && value <= 1)) {
                log.error("{} invalidArgument reason=valueOutOfRange name={} value={}", LOG_TAG, name, value);
                throw new IllegalArgumentException("value must be in [0, 1]");
            }
        }
    }

    /** Moyenne géométrique pondérée ; les composantes de poids 0 sont ignorées. */
    public static double geometricMean(List<Component> components) {
        if (components == null) {
            log.error("{} invalidArgument reason=nullComponents", LOG_TAG);
            throw new NullPointerException("components must not be null");
        }
        double totalWeight = components.stream().mapToDouble(Component::weight).sum();
        if (!(totalWeight > 0)) {
            log.error("{} invalidArgument reason=noPositiveWeight count={}", LOG_TAG, components.size());
            throw new IllegalArgumentException("at least one component must have a positive weight");
        }
        double logSum = 0.0;
        for (Component component : components) {
            if (component.weight() == 0.0) {
                continue;
            }
            if (component.value() == 0.0) {
                log.debug("{} zeroComponent name={}", LOG_TAG, component.name());
                return 0.0;
            }
            logSum += component.weight() / totalWeight * Math.log(component.value());
        }
        return Math.exp(logSum);
    }
}
