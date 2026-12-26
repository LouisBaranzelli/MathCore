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
        CandleTimeGrid grid = CandleTimeGrid.of(candleTimeSerie);
        int first = Math.max(0, grid.grid().floorIndex(startLabel(timeFrame, zoneId)));
        int last = grid.lastClosedIndex(end);
        if (last < first) {
            log.error("{} noClosedCandle ticker={} timeFrame={} start={} end={}", LOG_TAG, instrument.getTicker(), timeFrame, start, end);
            throw new IllegalStateException("no closed " + timeFrame + " candle in the slice");
        }
        return new SliceCompositeCandleTimeSerie(candleTimeSerie, candleTimeSerie.getTimestamp(first), candleTimeSerie.getTimestamp(last));
    }

    /**
     * Date à chercher dans la grille pour le début de la tranche. En intraday, c'est l'instant lui-même : l'arrondir aux
     * heures de séance de chaque instrument donnerait des débuts différents.
     */
    private long startLabel(TimeFrame timeFrame, ZoneId zoneId) {
        return switch (timeFrame) {
            case D, WK -> {
                ZonedDateTime day = AlignerService.get().alignFloor(TimeTools.fromLongToZonedDateTime(start, zoneId), timeFrame);
                yield CandleTimestamps.toCommonTimestamp(TimeTools.fromZonedDateTimeToLong(day), timeFrame, zoneId);
            }
            case MI, MI5, MI15, MI30, HR -> start;
        };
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