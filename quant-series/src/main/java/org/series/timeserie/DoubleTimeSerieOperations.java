package org.series.timeserie;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;

import java.util.Objects;
import java.util.stream.IntStream;

public class DoubleTimeSerieOperations {

    private static final Logger log = LogManager.getLogger(DoubleTimeSerieOperations.class);
    private static final String LOG_TAG = "[DOUBLE TIME SERIE OPERATIONS]";

    private final DoubleTimeSerie timeSerie;

    public DoubleTimeSerieOperations(DoubleTimeSerie timeSerie) {
        log.trace("{} constructorEntry", LOG_TAG);
        if (timeSerie == null) {
            log.trace("{} invalidArgument reason=nullTimeSerie", LOG_TAG);
            throw new NullPointerException("timeSerie must not be null");
        }
        this.timeSerie = timeSerie;
        log.trace("{} constructorExit size={}", LOG_TAG, this.timeSerie.size());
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

        log.trace("{} multiplyIntermediate arraysComputed size={}", LOG_TAG, size);

        TimeGrid timeGrid = new IrregularTimeGrid(timestamps);
        DoubleTimeSerie result = new ImmutableDoubleTimeSerie(timeGrid, values);
        log.trace("{} multiplyCompleted resultSize={} scalar={}", LOG_TAG, result.size(), scalar);
        return result;
    }

    public DoubleTimeSerie minus(DoubleTimeSerie other) throws InvalidTimeSerieException {
        log.trace("{} minusStart otherSize={}", LOG_TAG, other != null ? other.size() : null);
        validate(other);

        int size = this.timeSerie.size();
        double[] values = new double[size];
        long[] timestamps = new long[size];

        IntStream.range(0, size).forEach(i -> {
            values[i] = this.timeSerie.getValue(i) - other.getValue(i);
            timestamps[i] = this.timeSerie.getTimestamp(i);
        });

        log.trace("{} minusIntermediate arraysComputed size={}", LOG_TAG, size);

        TimeGrid timeGrid = new IrregularTimeGrid(timestamps);
        DoubleTimeSerie result = new ImmutableDoubleTimeSerie(timeGrid, values);
        log.trace("{} minusCompleted resultSize={}", LOG_TAG, result.size());
        return result;
    }

    private void validate(DoubleTimeSerie other) {
        log.trace("{} validateStart", LOG_TAG);
        if (other == null) {
            log.trace("{} invalidArgument reason=nullOtherSeries", LOG_TAG);
            throw new NullPointerException("other must not be null");
        }

        if (other.size() != timeSerie.size()) {
            log.trace("{} validationFailed reason=sizeMismatch expected={} actual={}", LOG_TAG, timeSerie.size(), other.size());
            throw new IllegalArgumentException("cannot calculate: size different");
        }

        boolean isTsSync = IntStream.range(0, timeSerie.size())
                .allMatch(i -> other.getTimestamp(i) == timeSerie.getTimestamp(i));
        if (!isTsSync) {
            log.trace("{} validationFailed reason=timestampsNotSynchronized", LOG_TAG);
            throw new IllegalArgumentException("cannot calculate: time not sync");
        }

        log.trace("{} validateSuccess size={}", LOG_TAG, timeSerie.size());
    }
}