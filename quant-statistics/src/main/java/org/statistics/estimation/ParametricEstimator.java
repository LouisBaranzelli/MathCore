package org.statistics.estimation;

import org.math.vector.Vector;
import org.statistics.distributions.univariate.Distribution;

public interface ParametricEstimator<D extends Distribution> {

    D fit(Vector data);
}
