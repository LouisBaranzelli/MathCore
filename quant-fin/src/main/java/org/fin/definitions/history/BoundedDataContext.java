package org.fin.definitions.history;

import org.fin.definitions.assets.Instrument;
import org.fin.definitions.candles.CandleTimeSerie;
import org.fin.definitions.candles.SliceCompositeCandleTimeSerie;
import org.series.TimeTools;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

/**
 * Vue d'un contexte limitée d'un côté d'une coupure, sans fuite d'information (voir {@link DataContextSplitter}).
 * BEFORE : bougies terminées à la coupure ; AFTER : bougies ouvertes à la coupure ou après.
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
        long duration = TimeTools.fromDurationToLong(timeFrame.getDuration());
        int first = -1;
        int last = -1;
        for (int i = 0; i < serie.size(); i++) {
            long open = serie.getTimestamp(i);
            boolean inside = side == Side.BEFORE
                    ? open >= start && open + duration <= cut
                    : open >= cut && open <= end;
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
