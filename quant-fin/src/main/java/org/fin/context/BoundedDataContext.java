package org.fin.context;

import org.fin.instruments.Instrument;
import org.fin.candles.CandleTimeSerie;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vue d'un contexte limitée d'un côté d'une coupure, sans fuite d'information (voir {@link DataContextSplitter}).
 * BEFORE : bougies dont la période se termine au plus tard à la coupure ;
 * AFTER : bougies dont la période commence à la coupure ou après (voir {@link CandlePeriod}).
 * L'autre borne est celle de la source, dont les séries sont déjà limitées : elle n'est pas revérifiée.
 */
final class BoundedDataContext implements DataContext {

    private static final Logger log = LoggerFactory.getLogger(BoundedDataContext.class);
    private static final String LOG_TAG = "[BOUNDED DATA CONTEXT]";

    enum Side { BEFORE, AFTER }

    private final DataContext source;
    private final long start;
    private final long end;
    private final Side side;
    private final Map<TimeFrame, CandleTimeGrid> grids = new ConcurrentHashMap<>();

    BoundedDataContext(DataContext source, long start, long end, Side side) {
        this.source = source;
        this.start = start;
        this.end = end;
        this.side = side;
    }

    @Override
    public CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame) {
        return getTimeGrid(timeFrame).view(source.getCandleTimeSerie(instrument, timeFrame));
    }

    /**
     * Vue sur la grille de la source, calculée une fois par unité de temps.
     *
     * @throws IllegalStateException si aucune bougie complète n'est de ce côté de la coupure
     */
    @Override
    public CandleTimeGrid getTimeGrid(TimeFrame timeFrame) {
        return grids.computeIfAbsent(timeFrame, this::boundedGrid);
    }

    private CandleTimeGrid boundedGrid(TimeFrame timeFrame) {
        CandleTimeGrid sourceGrid = source.getTimeGrid(timeFrame);
        int first = side == Side.BEFORE ? 0 : firstStartedIndex(sourceGrid);
        int last = side == Side.BEFORE ? sourceGrid.lastClosedIndex(end) : sourceGrid.grid().size() - 1;
        if (last < first) {
            log.error("{} emptyPeriod timeFrame={} side={} start={} end={}", LOG_TAG, timeFrame, side, start, end);
            throw new IllegalStateException("no complete " + timeFrame + " candle on the " + side + " side of the split");
        }
        return sourceGrid.slice(first, last);
    }

    /** Index de la première bougie dont la période commence à la coupure ou après, la taille de la grille si aucune. */
    private int firstStartedIndex(CandleTimeGrid candleGrid) {
        TimeGrid grid = candleGrid.grid();
        int index = Math.max(0, grid.floorIndex(start));
        while (index < grid.size() && CandlePeriod.start(grid.getTimeStamp(index), candleGrid.timeFrame()) < start) {
            index++;
        }
        return index;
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
