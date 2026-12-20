package org.statistics.estimation.mle;

import org.statistics.estimation.VectorPointEstimate;
import org.math.vector.Vector;

public record MleResult(
        VectorPointEstimate estimate,
        double logLikelihoodMax
) {
    public Vector parameters() {
        return estimate.value();
    }
}