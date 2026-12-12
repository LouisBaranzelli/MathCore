package org.series.timeserie;

import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.stream.IntStream;

public class DoubleTimeSerieOperations {

    private static final Logger log = LoggerFactory.getLogger(DoubleTimeSerieOperations.class);
    private static final String LOG_TAG = "[DOUBLE TIME SERIE OPERATIONS]";

    private final DoubleTimeSerie timeSerie;

    public DoubleTimeSerieOperations(DoubleTimeSerie timeSerie) {
        if (timeSerie == null) {
            log.error("{} invalidArgument reason=nullTimeSerie", LOG_TAG);
            throw new NullPointerException("timeSerie must not be null");
        }
        this.timeSerie = timeSerie;
    }

    public DoubleTimeSerie multiply(double scalar) throws InvalidTimeSerieException {
        log.trace("{} multiplyStart size={} scalar={}", LOG_TAG, this.timeSerie.size(), scalar);

        int size = this.timeSerie.size();
        double[] values = new double[size];
        long[] timestamps = new long[size];

        IntStream.range(0, size).forEach(i -> {
            values[i] = scalar * this.timeSerie.getValue(i);
            timestamps[i] = this.timeSerie.getTimestamp(i);
        });

        TimeGrid timeGrid = new IrregularTimeGrid(timestamps);
        DoubleTimeSerie result = new ImmutableDoubleTimeSerie(timeGrid, values);
        log.debug("{} multiplyCompleted size={} scalar={}", LOG_TAG, result.size(), scalar);
        return result;
    }

    public DoubleTimeSerie minus(DoubleTimeSerie other) throws InvalidTimeSerieException {
        log.trace("{} minusStart size={} otherSize={}", LOG_TAG, this.timeSerie.size(), other != null ? other.size() : null);
        validate(other);

        int size = this.timeSerie.size();
        double[] values = new double[size];
        long[] timestamps = new long[size];

        IntStream.range(0, size).forEach(i -> {
            values[i] = this.timeSerie.getValue(i) - other.getValue(i);
            timestamps[i] = this.timeSerie.getTimestamp(i);
        });

        TimeGrid timeGrid = new IrregularTimeGrid(timestamps);
        DoubleTimeSerie result = new ImmutableDoubleTimeSerie(timeGrid, values);
        log.debug("{} minusCompleted size={}", LOG_TAG, result.size());
        return result;
    }

    private void validate(DoubleTimeSerie other) {
        if (other == null) {
            log.error("{} invalidArgument reason=nullOtherSeries", LOG_TAG);
            throw new NullPointerException("other must not be null");
        }

        if (other.size() != timeSerie.size()) {
            log.error("{} invalidArgument reason=sizeMismatch expected={} actual={}", LOG_TAG, timeSerie.size(), other.size());
            throw new IllegalArgumentException("cannot calculate: size different");
        }

        boolean isTsSync = IntStream.range(0, timeSerie.size())
                .allMatch(i -> other.getTimestamp(i) == timeSerie.getTimestamp(i));
        if (!isTsSync) {
            log.error("{} invalidArgument reason=timestampsNotSynchronized", LOG_TAG);
            throw new IllegalArgumentException("cannot calculate: time not sync");
        }
    }
}