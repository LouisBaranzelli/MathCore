package org.fin.definitions.candles;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.series.InvalidTimeSerieException;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.DoubleTimeSerieOperations;
import org.series.timeserie.ImmutableDoubleTimeSerie;

import java.util.Objects;
import java.util.stream.IntStream;

public class CandleSeriesOperations {

    private static final Logger log = LogManager.getLogger(CandleSeriesOperations.class);
    private static final String LOG_TAG = "[CANDLE SERIES OPERATIONS]";

    private final CandleTimeSerie candleTimeSerie;

    public CandleSeriesOperations(CandleTimeSerie candleTimeSerie) {
        log.debug("{} constructorEntry", LOG_TAG);
        this.candleTimeSerie = Objects.requireNonNull(candleTimeSerie, "candleTimeSerie must not be null");
        log.debug("{} constructorExit size={} timeFrame={}", LOG_TAG, this.candleTimeSerie.size(), this.candleTimeSerie.getTimeFrame());
    }

    public CandleTimeSerie minus(CandleTimeSerie other) throws InvalidTimeSerieException {
        log.debug("{} minusStart otherSize={}", LOG_TAG, other != null ? other.size() : null);
        validate(other);

        int size = this.candleTimeSerie.size();

        log.debug("{} minusIntermediate arraysComputed size={}", LOG_TAG, size);

        assert other != null;
        DoubleTimeSerie openTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getOpenTimeSerie()).minus(other.getOpenTimeSerie());
        DoubleTimeSerie closeTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getCloseTimeSerie()).minus(other.getCloseTimeSerie());
        DoubleTimeSerie highTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getHighTimeSerie()).minus(other.getHighTimeSerie());
        DoubleTimeSerie lowTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getLowTimeSerie()).minus(other.getLowTimeSerie());
        DoubleTimeSerie volumeTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getVolumeTimeSerie()).minus(other.getVolumeTimeSerie());

        CandleTimeSerie result = new AnonymousCandleTimeSerie(
                this.candleTimeSerie.getTimeFrame(), openTs, highTs, lowTs, closeTs, volumeTs
        );
        log.debug("{} minusCompleted size={} timeFrame={}", LOG_TAG, result.size(), result.getTimeFrame());
        return result;
    }

    private void validate(CandleTimeSerie other) {
        log.debug("{} validateStart", LOG_TAG);
        if (other == null) {
            log.debug("{} invalidArgument reason=nullOtherSeries", LOG_TAG);
            throw new NullPointerException("other must not be null");
        }
        if (other.size() != candleTimeSerie.size()) {
            log.debug("{} validationFailed reason=sizeMismatch expected={} actual={}", LOG_TAG, candleTimeSerie.size(), other.size());
            throw new IllegalArgumentException("[SPREAD] can not calculate: size different");
        }
        if (other.getTimeFrame() != candleTimeSerie.getTimeFrame()) {
            log.debug("{} validationFailed reason=timeFrameMismatch expected={} actual={}", LOG_TAG, candleTimeSerie.getTimeFrame(), other.getTimeFrame());
            throw new IllegalArgumentException("[SPREAD] can not calculate: timeframe different");
        }
        boolean isTsSync = IntStream.range(0, candleTimeSerie.size())
                .allMatch(i -> other.getTimestamp(i) == candleTimeSerie.getTimestamp(i));
        if (!isTsSync) {
            log.debug("{} validationFailed reason=timestampsNotSynchronized", LOG_TAG);
            throw new IllegalArgumentException("[SPREAD] can not calculate: time not sync");
        }
        log.debug("{} validateSuccess size={}", LOG_TAG, candleTimeSerie.size());
    }

    public CandleTimeSerie multiply(double scalar) throws InvalidTimeSerieException {
        log.debug("{} multiplyStart size={} scalar={}", LOG_TAG, this.candleTimeSerie.size(), scalar);

        DoubleTimeSerie openTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getOpenTimeSerie()).multiply(scalar);
        DoubleTimeSerie closeTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getCloseTimeSerie()).multiply(scalar);
        DoubleTimeSerie highTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getHighTimeSerie()).multiply(scalar);
        DoubleTimeSerie lowTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getLowTimeSerie()).multiply(scalar);
        DoubleTimeSerie volumeTs = new DoubleTimeSerieOperations(this.candleTimeSerie.getVolumeTimeSerie()).multiply(scalar);

        CandleTimeSerie result = new AnonymousCandleTimeSerie(
                this.candleTimeSerie.getTimeFrame(), openTs, highTs, lowTs, closeTs, volumeTs
        );
        log.debug("{} multiplyCompleted size={} timeFrame={}", LOG_TAG, result.size(), result.getTimeFrame());
        return result;
    }
}