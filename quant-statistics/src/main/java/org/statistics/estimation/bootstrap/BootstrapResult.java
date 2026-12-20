package org.statistics.estimation.bootstrap;

import org.statistics.sample.Sample;
import org.statistics.estimation.PointEstimate;


public record BootstrapResult (

        PointEstimate<Double> pointEstimate,
        Sample bootstrapEstimates

) {
}