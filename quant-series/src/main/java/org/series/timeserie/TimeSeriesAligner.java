package org.series.timeserie;

import org.series.InvalidTimeSerieException;
import org.series.TimeTools;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeGrid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.Comparator;

public class TimeSeriesAligner {

    private static final Logger log = LoggerFactory.getLogger(TimeSeriesAligner.class);
    private static final String LOG_TAG = "[TIME SERIES ALIGNER]";

    private final ImputationStrategy imputationStrategy;

    public TimeSeriesAligner(ImputationStrategy imputationStrategy) {
        if (imputationStrategy == null) {
            log.error("{} invalidArgument reason=nullImputationStrategy", LOG_TAG);
            throw new IllegalArgumentException("ImputationStrategy cannot be null");
        }
        this.imputationStrategy = imputationStrategy;
    }

    public DoubleTimeSerie align(Observation[] values, TimeGrid targetGrid) throws InvalidTimeSerieException {
        if (values == null || targetGrid == null) {
            log.error("{} invalidArgument reason=nullInput", LOG_TAG);
            throw new IllegalArgumentException("Inputs cannot be null");
        }
        log.trace("{} alignStart size={} targetSize={} strategy={}", LOG_TAG, values.length, targetGrid.size(),
                imputationStrategy.getClass().getSimpleName());
        if (values.length == 0) {
            log.error("{} invalidArgument reason=emptySeries", LOG_TAG);
            throw new InvalidTimeSerieException("Time series empty");
        }

        Observation[] observations = values.clone();
        Arrays.sort(observations, Comparator.comparing(Observation::getDateTime));

        int m = observations.length;
        long[] sortedRawDates = new long[m];
        double[] sortedValues = new double[m];

        for (int i = 0; i < m; i++) {
            Observation obs = observations[i];
            sortedRawDates[i] = obs.getDateTime();
            sortedValues[i] = obs.getDoubleValue();
        }

        double[] alignedValues = imputationStrategy.alignAndImpute(sortedRawDates, sortedValues, targetGrid);

        DoubleTimeSerie result = new ImmutableDoubleTimeSerie(targetGrid, alignedValues);
        log.debug("{} alignCompleted size={}", LOG_TAG, result.size());
        return result;
    }
}