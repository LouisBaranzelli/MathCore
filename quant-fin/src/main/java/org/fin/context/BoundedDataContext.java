package org.fin.context;

import org.fin.instruments.Instrument;
import org.fin.candles.CandleTimeSerie;
import org.fin.candles.SliceCompositeCandleTimeSerie;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.util.Set;

/**
 * Vue d'un contexte limitée d'un côté d'une coupure, sans fuite d'information (voir {@link DataContextSplitter}).
 * BEFORE : bougies dont la période se termine au plus tard à la coupure ;
 * AFTER : bougies dont la période commence à la coupure ou après (voir {@link CandlePeriod}).
 */
final class BoundedDataContext implements DataContext {

    private static final Logger log = LoggerFactory.getLogger(BoundedDataContext.class);
    private static final String LOG_TAG = "[BOUNDED DATA CONTEXT]";

    enum Side { BEFORE, AFTER }

    private final DataContext source;
    private final long start;
    private final long end;
    private final Side side;

    BoundedDataContext(DataContext source, long start, long end, Side side) {
        this.source = source;
        this.start = start;
        this.end = end;
        this.side = side;
    }

    @Override
    public CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = source.getCandleTimeSerie(instrument, timeFrame);
        long cut = side == Side.BEFORE ? end : start;
        ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
        int first = -1;
        int last = -1;
        for (int i = 0; i < serie.size(); i++) {
            long timestamp = serie.getTimestamp(i);
            boolean inside = side == Side.BEFORE
                    ? timestamp >= start && CandlePeriod.end(timestamp, timeFrame, zoneId) <= cut
                    : CandlePeriod.start(timestamp, timeFrame, zoneId) >= cut && timestamp <= end;
            if (inside) {
                first = first == -1 ? i : first;
                last = i;
            }
        }
        if (first == -1) {
            log.error("{} emptyPeriod ticker={} timeFrame={} side={} start={} end={}",
                    LOG_TAG, instrument.getTicker(), timeFrame, side, start, end);
            throw new IllegalStateException("no complete " + timeFrame + " candle on the " + side + " side of the split");
        }
        return new SliceCompositeCandleTimeSerie(serie, serie.getTimestamp(first), serie.getTimestamp(last));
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

    @Override
    public long getStart() {
        return start;
    }

    @Override
    public long getEnd() {
        return end;
    }
}
