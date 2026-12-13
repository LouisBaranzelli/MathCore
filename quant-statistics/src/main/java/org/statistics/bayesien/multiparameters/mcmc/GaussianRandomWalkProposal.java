package org.statistics.bayesien.multiparameters.mcmc;

import org.math.vector.ArrayVector;
import org.math.vector.Vector;

import java.util.Objects;
import java.util.Random;

public class GaussianRandomWalkProposal implements ProposalDistribution {

    private final double stepSize;
    private final Random random;

    public GaussianRandomWalkProposal(double stepSize) {
        this.stepSize = stepSize;
        this.random = new Random();
    }

    @Override
    public Vector propose(Vector currentTheta) {
        int dim = currentTheta.size();
        double[] proposedValues = new double[dim];

        for (int i = 0; i < dim; i++) {
            proposedValues[i] = currentTheta.getValue(i) + random.nextGaussian() * stepSize;
        }

        return new ArrayVector(proposedValues);
    }
}