package org.statistics.estimation.bootstrap;

import org.statistics.estimation.Estimator;
import org.statistics.estimation.PointEstimate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.estimation.bootstrap.BootstrapResult;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.statistics.sample.Sample;
import org.math.common.PerformanceMonitor;


import java.util.Objects;
import java.util.random.RandomGenerator;

public class NonParametricBootstrap {

    private static final Logger log = LoggerFactory.getLogger(NonParametricBootstrap.class);
    private static final String LOG_TAG = "[NON PARAMETRIC BOOTSTRAP]";

    private final int resampleCount;
    private final RandomGenerator rng;

    public NonParametricBootstrap(int resampleCount, RandomGenerator rng) {
        if (resampleCount < 100) {
            log.error("{} invalidArgument reason=resampleCountTooSmall resampleCount={} minimum=100", LOG_TAG, resampleCount);
            throw new IllegalArgumentException("resample size < 100.");
        }
        this.resampleCount = resampleCount;
        this.rng = Objects.requireNonNull(rng);
    }

    public BootstrapResult run(
            Estimator<Double, Vector> estimator,
            Vector data) {
        int n = data.size();
        if (n < 5) {
            log.error("{} invalidArgument reason=sampleTooSmall size={} minimum=5", LOG_TAG, n);
            throw new IllegalArgumentException("Sample size < 5 for the bootstrap.");
        }

        log.trace("{} bootstrapStart size={} resampleCount={}", LOG_TAG, n, resampleCount);

        return PerformanceMonitor.measure(log, LOG_TAG, "bootstrap", () -> {
            PointEstimate<Double> originalEstimate = estimator.estimate(data);
            double[] estimates = new double[resampleCount];

            for (int b = 0; b < resampleCount; b++) {
                double[] buffer = new double[n];
                for (int i = 0; i < n; i++) {
                    buffer[i] = data.getValue(rng.nextInt(n));
                }
                estimates[b] = estimator.estimate(new ArrayVector(buffer)).value();
            }

            log.debug("{} bootstrapCompleted size={} resampleCount={}", LOG_TAG, n, resampleCount);
            return new BootstrapResult(originalEstimate, new Sample(estimates));
        });
    }
}