package org.fin.context;

import org.fin.calendar.CandleTimestamps;

import lombok.Getter;
import org.fin.instruments.Instrument;
import org.fin.candles.CandleTimeSerie;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vue d'un contexte entre deux instants, telle qu'on la connaît à {@code end} : seules les bougies clôturées à
 * {@code end} sont visibles, quelle que soit l'unité de temps.
 */
public class SliceDataContext implements DataContext {

    private static final Logger log = LoggerFactory.getLogger(SliceDataContext.class);
    private static final String LOG_TAG = "[SLICE DATA CONTEXT]";

    private final DataContext source;
    private final Map<TimeFrame, CandleTimeGrid> grids = new ConcurrentHashMap<>();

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
        return getTimeGrid(timeFrame).view(source.getCandleTimeSerie(instrument, timeFrame));
    }

    /**
     * Vue sur la grille de la source, calculée une fois par unité de temps : de la dernière bougie datée au plus tard du
     * début de la tranche à la dernière clôturée à la fin.
     * <p>
     * En {@code D} et en intraday, la première bougie est donc celle en cours au début ou, à défaut (nuit, week-end), la
     * précédente. En {@code WK}, datée du vendredi, c'est la semaine précédente si la tranche commence entre lundi et jeudi,
     * la semaine en cours sinon.
     *
     * @throws IllegalStateException si aucune bougie de la tranche n'est clôturée
     */
    @Override
    public CandleTimeGrid getTimeGrid(TimeFrame timeFrame) {
        return grids.computeIfAbsent(timeFrame, this::sliceGrid);
    }

    private CandleTimeGrid sliceGrid(TimeFrame timeFrame) {
        CandleTimeGrid sourceGrid = source.getTimeGrid(timeFrame);
        int first = Math.max(0, sourceGrid.grid().floorIndex(startLabel(timeFrame)));
        int last = sourceGrid.lastClosedIndex(end);
        if (last < first) {
            log.error("{} noClosedCandle timeFrame={} start={} end={}", LOG_TAG, timeFrame, start, end);
            throw new IllegalStateException("no closed " + timeFrame + " candle in the slice");
        }
        return sourceGrid.slice(first, last);
    }

    /**
     * Date du début de la tranche, à chercher dans la grille. En {@code D} et {@code WK}, {@code start} peut tomber un
     * jour différent selon le fuseau des instruments : on prend le plus tardif, pour ne montrer à aucun d'eux un jour
     * antérieur au début demandé.
     */
    private long startLabel(TimeFrame timeFrame) {
        return getInstruments().stream()
                .mapToLong(instrument -> CandleTimestamps.toCommonTimestamp(start, timeFrame, instrument.getZoneIdEnum().getZoneId()))
                .max()
                .orElseThrow(() -> new IllegalStateException("context has no instrument"));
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