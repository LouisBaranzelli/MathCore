package org.math.optimizer;

import org.math.matrix.Matrix;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;

import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

public class OptimizerMaison {
    int gridSize = 0;
    int vectorSize;
    List<Vector> arguments;

    public OptimizerMaison(List<Vector> arguments){
        arguments.forEach(v -> gridSize+=v.size());
        vectorSize = arguments.size();
        this.arguments = arguments;
    }

    Vector optimize(Function<Vector, Double> costFunction) {
        double min = Double.MAX_VALUE;
        Vector optmzVector =null;
        double localmin = Double.MAX_VALUE;
        for (int i=0 ; i<gridSize;i++){
            Vector arg = getArgument(i);
            localmin = Double.min(min, costFunction.apply(arg));
            if (localmin < min && isValidMin(arg)){
                optmzVector = arg;
                min=localmin;
                // on regarde les voisin pour verifier si on est sur un plateau
            }
        }
        return optmzVector;
    }

    private boolean isValidMin(Vector arg) {

    }


    private Vector getArgument(int n){
        double[] output = new double[vectorSize];
        IntStream.range(0, vectorSize).forEach(i ->{
            output[i] = n%arguments.size();
        });
        return ArrayVector.of(output);
    }

}
