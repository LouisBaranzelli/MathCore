package org.math.optimizer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Vérifie la numérotation des combinaisons et le choix d'un minimum sur un plateau. */
@DisplayName("Recherche sur grille")
class GridSearchOptimizerTest {

    // Grille 2 x 3, soit 6 combinaisons
    private static final List<Vector> GRID = List.of(ArrayVector.of(3.0, 4.0), ArrayVector.of(1.0, 2.0, 3.0));

    @ParameterizedTest(name = "n={0} : ({1}, {2})")
    @CsvSource({"0, 3, 1", "1, 4, 1", "2, 3, 2", "3, 4, 2", "4, 3, 3", "5, 4, 3"})
    @DisplayName("Passe du numéro à la combinaison et inversement")
    void shouldConvertBothWays(int n, double first, double second) {
        GridSearchOptimizer optimizer = new GridSearchOptimizer(GRID, 0.30);

        assertEquals(ArrayVector.of(first, second), optimizer.getArgument(n));
        assertEquals(n, optimizer.getIndex(ArrayVector.of(first, second)));
    }

    @Test
    @DisplayName("Refuse le numéro d'une combinaison hors de la grille")
    void shouldRejectUnknownValue() {
        assertThrows(IllegalArgumentException.class, () -> new GridSearchOptimizer(GRID, 0.30).getIndex(ArrayVector.of(3.5, 1.0)));
    }

    @Test
    @DisplayName("Calcule le coût de chaque combinaison une seule fois")
    void shouldEvaluateEachCombinationOnce() {
        List<Vector> evaluated = new ArrayList<>();

        new GridSearchOptimizer(GRID, 0.30).optimize(arg -> {
            evaluated.add(arg);
            return 1.0;
        });

        assertEquals(List.of(ArrayVector.of(3.0, 1.0), ArrayVector.of(4.0, 1.0), ArrayVector.of(3.0, 2.0),
                ArrayVector.of(4.0, 2.0), ArrayVector.of(3.0, 3.0), ArrayVector.of(4.0, 3.0)), evaluated);
    }

    // Le pic à 7 (-0,80) est à côté d'un coût positif ; 4 est à 20 % de 3 et à 0 % de 5
    @Test
    @DisplayName("Préfère un plateau à un minimum isolé")
    void shouldPreferPlateauToIsolatedMinimum() {
        Map<Double, Double> costs = Map.of(3.0, -0.40, 4.0, -0.50, 5.0, -0.50, 6.0, 0.10, 7.0, -0.80);
        List<Vector> grid = List.of(ArrayVector.of(3.0, 4.0, 5.0, 6.0, 7.0));

        assertEquals(ArrayVector.of(4.0), new GridSearchOptimizer(grid, 0.30).optimize(arg -> costs.get(arg.getValue(0))));
        assertNull(new GridSearchOptimizer(grid, 0.10).optimize(arg -> costs.get(arg.getValue(0))));
    }

    // Le coût ne dépend que du second paramètre : -1, -1 puis -10, isolé
    @Test
    @DisplayName("Vérifie les voisines de chaque paramètre")
    void shouldCheckNeighborsOfEveryParameter() {
        Map<Double, Double> costs = Map.of(1.0, -1.0, 2.0, -1.0, 3.0, -10.0);

        Vector best = new GridSearchOptimizer(GRID, 0.30).optimize(arg -> costs.get(arg.getValue(1)));

        assertEquals(ArrayVector.of(3.0, 1.0), best);
    }

    // Le milieu a un coût non fini : les deux autres l'ont pour voisine
    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    @DisplayName("Exclut un coût non fini et ses voisines")
    void shouldRejectNonFiniteCost(double cost) {
        Map<Double, Double> costs = Map.of(1.0, -1.0, 2.0, cost, 3.0, -1.0);

        assertNull(new GridSearchOptimizer(List.of(ArrayVector.of(1.0, 2.0, 3.0)), 0.30).optimize(arg -> costs.get(arg.getValue(0))));
    }
}
