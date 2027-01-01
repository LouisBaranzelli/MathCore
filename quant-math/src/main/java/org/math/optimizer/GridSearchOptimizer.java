package org.math.optimizer;

import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Recherche sur grille : calcule le coût de toutes les combinaisons, puis garde la moins chère qui est sur un plateau.
 * Chaque combinaison a un numéro n, de 0 à gridSize - 1.
 */
public class GridSearchOptimizer {

    private static final Logger log = LoggerFactory.getLogger(GridSearchOptimizer.class);
    private static final String LOG_TAG = "[GRID SEARCH OPTIMIZER]";

    int gridSize = 1;
    int vectorSize;
    List<Vector> arguments;
    double maxDrop;

    /**
     * @param arguments valeurs à tester, un vecteur par paramètre, sans doublon et triées : les voisines d'une valeur
     *                  sont la précédente et la suivante
     * @param maxDrop   écart relatif maximal avec chaque voisine pour parler de plateau (0,3 = 30 %)
     */
    public GridSearchOptimizer(List<Vector> arguments, double maxDrop){
        arguments.forEach(v -> gridSize*=v.size());
        vectorSize = arguments.size();
        this.arguments = arguments;
        this.maxDrop = maxDrop;
    }

    /**
     * Logge chaque combinaison dès qu'elle est calculée, puis un bilan de toutes les combinaisons, de la moins chère à
     * la plus chère.
     *
     * @return la combinaison retenue, ou null si aucune n'est sur un plateau
     */
    public Vector optimize(Function<Vector, Double> costFunction) {
        // Un seul appel par combinaison : les voisines sont ensuite relues dans le tableau.
        double[] costs = new double[gridSize];
        log.info("{} optimizeStart gridSize={} maxDrop={} arguments={}", LOG_TAG, gridSize, maxDrop, arguments);
        for (int n=0 ; n<gridSize;n++){
            long start = System.nanoTime();
            costs[n] = costFunction.apply(getArgument(n));
            log.info("{} combinationEvaluated progress={}/{} point={} cost={} seconds={}", LOG_TAG, n + 1, gridSize,
                    getArgument(n), format("%.4f", costs[n]), format("%.1f", (System.nanoTime() - start) / 1e9));
        }

        double min = Double.POSITIVE_INFINITY;
        Vector optmzVector = null;
        for (int n=0 ; n<gridSize;n++){
            Vector arg = getArgument(n);
            if (costs[n] < min && isValidMin(arg, costs)){
                optmzVector = arg;
                min = costs[n];
            }
        }
        log.info("{} optimizeCompleted plateau={} best={} cost={} maxDrop={}{}", LOG_TAG, optmzVector != null, optmzVector,
                optmzVector == null ? "n/a" : format("%.4f", min), maxDrop, report(costs));
        return optmzVector;
    }

    /** Une ligne par combinaison, triées par coût (NaN à la fin) : valeurs, coût et plateau ou non. */
    private String report(double[] costs) {
        return IntStream.range(0, gridSize).boxed()
                .sorted(Comparator.comparingDouble(n -> costs[n]))
                .map(n -> String.format(Locale.ROOT, "\n  point=%-20s cost=%9.4f plateau=%b", getArgument(n), costs[n], isValidMin(getArgument(n), costs)))
                .collect(Collectors.joining());
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }

    /**
     * Vrai si le coût change d'au plus maxDrop quand un seul paramètre est décalé d'un cran. Un coût non fini (NaN,
     * infini), sur la combinaison ou une voisine, exclut le plateau. Au bord de la grille, un côté n'est pas vérifié.
     */
    private boolean isValidMin(Vector arg, double[] costs) {
        double cost = costs[getIndex(arg)];
        if (!Double.isFinite(cost)){
            return false;
        }
        for (int i=0 ; i<vectorSize;i++){
            Vector values = arguments.get(i);
            int position = getPosition(values, arg.getValue(i));
            for (int neighborPosition : new int[]{position - 1, position + 1}){
                if (neighborPosition < 0 || neighborPosition >= values.size()){
                    continue;
                }
                double[] neighbor = arg.toArray();
                neighbor[i] = values.getValue(neighborPosition);
                double gap = Math.abs(costs[getIndex(ArrayVector.of(neighbor))] - cost);
                // Écrit avec ! pour refuser aussi un écart NaN.
                if (!(gap <= maxDrop * Math.abs(cost))){
                    return false;
                }
            }
        }
        return true;
    }

    /** Numéro n vers combinaison : n % taille donne la position dans un paramètre, n / taille passe au suivant. */
    Vector getArgument(int n){
        double[] output = new double[vectorSize];
        for (int i=0 ; i<vectorSize;i++){
            Vector values = arguments.get(i);
            output[i] = values.getValue(n % values.size());
            n /= values.size();
        }
        return ArrayVector.of(output);
    }

    /** Combinaison vers numéro n, l'inverse de {@link #getArgument}. */
    int getIndex(Vector arg){
        int n = 0;
        int step = 1;
        for (int i=0 ; i<vectorSize;i++){
            Vector values = arguments.get(i);
            n += getPosition(values, arg.getValue(i)) * step;
            step *= values.size();
        }
        return n;
    }

    private static int getPosition(Vector values, double value){
        for (int position=0 ; position<values.size();position++){
            if (values.getValue(position) == value){
                return position;
            }
        }
        throw new IllegalArgumentException("value " + value + " is not in " + values);
    }

}
