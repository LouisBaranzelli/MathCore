package org.math.optimizer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérifie la recherche sur grille : parcours complet, tirage aléatoire et pertes non finies. */
@DisplayName("Recherche sur grille")
class GridSearchOptimizerTest {

    private static final long SEED = 42L;

    // Grille 3 x 2, soit 6 combinaisons
    private final List<Vector> candidates = List.of(ArrayVector.of(1.0, 2.0, 3.0), ArrayVector.of(10.0, 20.0));

    private List<Vector> evaluated;
    private Function<Vector, Double> sum;

    @BeforeEach
    void setUp() {
        evaluated = new ArrayList<>();
        sum = p -> {
            evaluated.add(p);
            return p.getValue(0) + p.getValue(1);
        };
    }

    @Test
    @DisplayName("Renvoie la combinaison de plus faible perte, dans l'ordre des paramètres")
    void shouldReturnBestCombination() {
        Vector best = new GridSearchOptimizer(100, SEED).optimize(sum, candidates, y -> Math.abs(y - 22.0));

        assertEquals(ArrayVector.of(2.0, 20.0), best);
    }

    @Test
    @DisplayName("Accepte une fonction dont le résultat n'est pas un nombre")
    void shouldAcceptAnyResultType() {
        Vector best = new GridSearchOptimizer(100, SEED)
                .optimize(p -> List.of(p.getValue(0), p.getValue(1)), candidates, r -> r.get(1) - r.get(0));

        assertEquals(ArrayVector.of(3.0, 10.0), best);
    }

    // Borne : la taille de la grille est égale au nombre maximal d'évaluations
    @Test
    @DisplayName("Teste chaque combinaison une seule fois quand la grille tient dans le budget")
    void shouldEvaluateWholeGrid() {
        new GridSearchOptimizer(6, SEED).optimize(sum, candidates, y -> y);

        assertEquals(List.of(
                ArrayVector.of(1.0, 10.0), ArrayVector.of(1.0, 20.0),
                ArrayVector.of(2.0, 10.0), ArrayVector.of(2.0, 20.0),
                ArrayVector.of(3.0, 10.0), ArrayVector.of(3.0, 20.0)), evaluated);
    }

    @Test
    @DisplayName("Tire des combinaisons distinctes, sans dépasser le budget, quand la grille est trop grande")
    void shouldSampleDistinctCombinations() {
        new GridSearchOptimizer(5, SEED).optimize(sum, candidates, y -> y);

        assertEquals(5, evaluated.size());
        assertEquals(5, new HashSet<>(evaluated).size());
    }

    @Test
    @DisplayName("Tire les mêmes combinaisons avec la même graine")
    void shouldBeReproducible() {
        GridSearchOptimizer optimizer = new GridSearchOptimizer(3, SEED);

        optimizer.optimize(sum, candidates, y -> y);
        optimizer.optimize(sum, candidates, y -> y);

        assertEquals(evaluated.subList(0, 3), evaluated.subList(3, 6));
    }

    @Test
    @DisplayName("Garde la première combinaison testée en cas d'égalité")
    void shouldKeepFirstOnTie() {
        Vector best = new GridSearchOptimizer(100, SEED).optimize(sum, candidates, y -> 0.0);

        assertEquals(ArrayVector.of(1.0, 10.0), best);
    }

    // log(y - 11) vaut -infini pour (1, 10), 0 pour (2, 10) et plus de 0 ensuite
    @Test
    @DisplayName("Écarte une combinaison dont la perte est infinie")
    void shouldIgnoreInfiniteLoss() {
        Vector best = new GridSearchOptimizer(100, SEED).optimize(sum, candidates, y -> Math.log(y - 11.0));

        assertEquals(ArrayVector.of(2.0, 10.0), best);
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    @DisplayName("Échoue si aucune combinaison n'a une perte finie")
    void shouldFailWithoutFiniteLoss(double loss) {
        GridSearchOptimizer optimizer = new GridSearchOptimizer(100, SEED);

        assertThrows(ConvergenceException.class, () -> optimizer.optimize(sum, candidates, y -> loss));
        assertEquals(6, evaluated.size());
    }

    @Test
    @DisplayName("Refuse une liste de paramètres vide")
    void shouldRejectEmptyCandidates() {
        GridSearchOptimizer optimizer = new GridSearchOptimizer(100, SEED);

        assertThrows(IllegalArgumentException.class, () -> optimizer.optimize(sum, List.of(), y -> y));
        assertTrue(evaluated.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    @DisplayName("Refuse un nombre maximal d'évaluations nul ou négatif")
    void shouldRejectNonPositiveBudget(int maxEvaluations) {
        assertThrows(IllegalArgumentException.class, () -> new GridSearchOptimizer(maxEvaluations, SEED));
    }
}
