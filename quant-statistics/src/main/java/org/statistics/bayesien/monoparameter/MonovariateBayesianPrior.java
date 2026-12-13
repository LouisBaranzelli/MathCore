package org.statistics.bayesien.monoparameter;

import org.statistics.distributions.monovariate.continuous.ContinuousDistribution;

public class MonovariateBayesianPrior {

    private final ContinuousDistribution distribution;

    public MonovariateBayesianPrior(ContinuousDistribution distribution) {
        this.distribution = distribution;
    }

    public double density(double theta) {
        return distribution.density(theta);
    }

    public ContinuousDistribution getDistribution() {
        return distribution;
    }

    String getLabel(){
        return distribution.getLabel();
    }
}