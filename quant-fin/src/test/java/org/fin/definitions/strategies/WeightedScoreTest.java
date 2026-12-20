package org.fin.definitions.strategies;

import org.fin.definitions.strategies.WeightedScore.Component;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests de {@link WeightedScore} : moyenne géométrique pondérée, normalisation des poids, cas nuls. */
@DisplayName("Score pondéré par moyenne géométrique")
class WeightedScoreTest {

    private static final double EPSILON = 1e-12;

    @Test
    @DisplayName("Avec des poids égaux, vaut la racine n-ième du produit")
    void shouldMatchNthRootOfProduct() {
        double score = WeightedScore.geometricMean(List.of(
                new Component("a", 1, 0.9), new Component("b", 1, 0.6), new Component("c", 1, 0.3)));

        assertEquals(Math.cbrt(0.9 * 0.6 * 0.3), score, EPSILON);
    }

    /** 0,9^0,5 · 0,6^0,25 · 0,3^0,25 ≈ 0,618. */
    @Test
    @DisplayName("Élève chaque composante à la puissance de son poids normalisé")
    void shouldApplyNormalizedWeights() {
        double score = WeightedScore.geometricMean(List.of(
                new Component("a", 2, 0.9), new Component("b", 1, 0.6), new Component("c", 1, 0.3)));

        assertEquals(Math.pow(0.9, 0.5) * Math.pow(0.6, 0.25) * Math.pow(0.3, 0.25), score, EPSILON);
    }

    @Test
    @DisplayName("Garde l'échelle : des composantes identiques donnent cette valeur")
    void shouldPreserveScale() {
        double score = WeightedScore.geometricMean(List.of(
                new Component("a", 1, 0.8), new Component("b", 3, 0.8), new Component("c", 2, 0.8)));

        assertEquals(0.8, score, EPSILON);
    }

    @Test
    @DisplayName("Une composante nulle de poids non nul annule le score")
    void zeroComponentShouldGiveZero() {
        double score = WeightedScore.geometricMean(List.of(new Component("a", 1, 0.0), new Component("b", 1, 1.0)));

        assertEquals(0.0, score, EPSILON);
    }

    /** Sans exclusion, 0 · ln 0 donnerait NaN. */
    @Test
    @DisplayName("Ignore une composante de poids nul, même nulle")
    void shouldIgnoreZeroWeight() {
        double score = WeightedScore.geometricMean(List.of(new Component("a", 0, 0.0), new Component("b", 1, 0.7)));

        assertEquals(0.7, score, EPSILON);
    }

    @Test
    @DisplayName("Rejette des poids tous nuls")
    void shouldRejectNoPositiveWeight() {
        assertThrows(IllegalArgumentException.class,
                () -> WeightedScore.geometricMean(List.of(new Component("a", 0, 0.5))));
    }

    @ParameterizedTest(name = "value = {0}")
    @ValueSource(doubles = {-0.1, 1.1, Double.NaN})
    @DisplayName("Rejette une composante hors de [0, 1]")
    void shouldRejectValueOutOfRange(double value) {
        assertThrows(IllegalArgumentException.class, () -> new Component("a", 1, value));
    }

    @ParameterizedTest(name = "weight = {0}")
    @ValueSource(doubles = {-1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un poids négatif ou non fini")
    void shouldRejectInvalidWeight(double weight) {
        assertThrows(IllegalArgumentException.class, () -> new Component("a", weight, 0.5));
    }
}
