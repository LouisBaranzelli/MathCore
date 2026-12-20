package org.statistics.distributions.univariate.discrete;

import org.statistics.distributions.univariate.Distribution;

public interface DiscreteDistribution extends Distribution {

    /**
     * Calcule la masse de probabilite P(X = k).
     */
    double pmf(int k);
}