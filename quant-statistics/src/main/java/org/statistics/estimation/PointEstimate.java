package org.statistics.estimation;

import org.math.matrix.Matrix;


public interface PointEstimate <T> {

    T value();

    long sampleSize();

    Matrix covarianceMatrix();
}