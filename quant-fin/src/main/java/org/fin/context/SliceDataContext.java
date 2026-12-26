package org.fin.context;

import org.fin.calendar.AlignerService;
import org.fin.calendar.CandleTimestamps;

import lombok.Getter;
import org.fin.instruments.Instrument;
import org.fin.candles.CandleTimeSerie;
import org.fin.candles.SliceCompositeCandleTimeSerie;
import org.series.TimeTools;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.Set;

/**
 * Vue d'un contexte entre deux instants, telle qu'on la connaît à {@code end} : seules les bougies clôturées à
 * {@code end} sont visibles, quelle que soit l'unité de temps.
 */
public class SliceDataContext implements DataContext {

    private static final Logger log = LoggerFactory.getLogger(SliceDataContext.class);
    private static final String LOG_TAG = "[SLICE DATA CONTEXT]";

    private final DataContext source;

    @Getter
    private final long start;

    @Getter
    private final long end;

    public SliceDataContext(long start, long end, DataContext source) {

        this.source = Objects.requireNonNull(source, "Source DataContext cannot be null");

        if (start > end) {
            throw new IllegalArgumentException(String.format("Start timestamp (%d) cannot be greater than end timestamp (%d)", start, end));
        }

        if (start < source.getStart()) {
            throw new IllegalArgumentException(String.format("Slice start (%d) is before source start (%d)", start, source.getStart()));
        }

        if (end > source.getEnd()) {
            throw new IllegalArgumentException(String.format("Slice end (%d) is after source end (%d)", end, source.getEnd()));
        }

        this.start = start;
        this.end = end;
    }

    @Override
    public CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie candleTimeSerie = source.getCandleTimeSerie(instrument, timeFrame);
        ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
        ZonedDateTime sliceStart = AlignerService.get(instrument).alignFloor(TimeTools.fromLongToZonedDateTime(start, zoneId), timeFrame);
        long first = CandleTimestamps.toCommonTimestamp(TimeTools.fromZonedDateTimeToLong(sliceStart), timeFrame, zoneId);
        int last = CandleTimeGrid.of(candleTimeSerie).lastClosedIndex(end);
        if (last == -1 || candleTimeSerie.getTimestamp(last) < first) {
            log.error("{} noClosedCandle ticker={} timeFrame={} start={} end={}", LOG_TAG, instrument.getTicker(), timeFrame, start, end);
            throw new IllegalStateException("no closed " + timeFrame + " candle in the slice");
        }
        return new SliceCompositeCandleTimeSerie(candleTimeSerie, first, candleTimeSerie.getTimestamp(last));
    }

    /** Vue sur une source : sa taille dépend de ses bornes, lue sur la série d'un instrument (séries alignées). */
    @Override
    public int getSize(TimeFrame timeFrame) {
        Instrument any = getInstruments().stream()
                .findAny()
                .orElseThrow(() -> new IllegalStateException("context has no instrument"));
        return getCandleTimeSerie(any, timeFrame).size();
    }

    @Override
    public long getCurrentTimestamp() {
        return end;
    }

    @Override
    public Set<Instrument> getInstruments() {
        return source.getInstruments();
    }

    @Override
    public double getPercentLoaded() {
        return source.getPercentLoaded();
    }

    @Override
    public TimeFrame[] getTimeFrames() {
        return source.getTimeFrames();
    }
}