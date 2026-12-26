package org.fin.context;

import org.fin.calendar.CandleTimestamps;
import org.fin.candles.CandleTimeSerie;
import org.fin.candles.SliceCompositeCandleTimeSerie;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.SliceTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * Grille de bougies : des dates et l'unité de temps qui leur donne leur sens.
 * <p>
 * En {@code D} et {@code WK}, la date est une étiquette de jour : l'heure, fixée à minuit UTC, ne porte aucune
 * information (voir {@link CandleTimestamps}). De {@code MI} à {@code HR}, c'est l'instant d'ouverture. Deux grilles
 * d'unités de temps différentes ne sont donc pas comparables et ne se fusionnent pas.
 */
public record CandleTimeGrid(TimeGrid grid, TimeFrame timeFrame) {

    private static final Logger log = LoggerFactory.getLogger(CandleTimeGrid.class);
    private static final String LOG_TAG = "[CANDLE TIME GRID]";

    public CandleTimeGrid {
        Objects.requireNonNull(grid, "grid must not be null");
        Objects.requireNonNull(timeFrame, "timeFrame must not be null");
    }

    /** Grille des dates de {@code serie} (copie). */
    public static CandleTimeGrid of(CandleTimeSerie serie) {
        long[] dates = IntStream.range(0, serie.size()).mapToLong(serie::getTimestamp).toArray();
        return new CandleTimeGrid(new IrregularTimeGrid(dates), serie.getTimeFrame());
    }

    /**
     * Index de la bougie à montrer pour {@code instant} : celle du même jour en {@code D}, de la même semaine en
     * {@code WK}, de l'intervalle en cours en intraday. À défaut (week-end, nuit), la précédente ; -1 si aucune.
     * <p>
     * La bougie renvoyée peut être encore ouverte à {@code instant} : sa clôture n'est alors pas connue, voir
     * {@link #lastClosedIndex}.
     *
     * @param zoneId fuseau qui détermine le jour de {@code instant} ; sans effet en intraday
     */
    public int floorIndex(long instant, ZoneId zoneId) {
        long label = CandleTimestamps.toCommonTimestamp(instant, timeFrame, zoneId);
        return switch (timeFrame) {
            // La bougie hebdomadaire est datée du vendredi : on cherche jusqu'à la fin de la semaine, pas jusqu'au jour.
            case D, WK -> grid.floorIndex(CandlePeriod.end(label, timeFrame) - 1);
            case MI, MI5, MI15, MI30, HR -> grid.floorIndex(label);
        };
    }

    /**
     * Index de la dernière bougie clôturée à {@code instant} (epoch secondes), -1 si aucune. Une bougie qui se clôture
     * exactement à {@code instant} est connue.
     */
    public int lastClosedIndex(long instant) {
        int index = grid.floorIndex(instant);
        // La bougie datée juste avant l'instant peut être encore ouverte : on recule jusqu'à une bougie clôturée.
        while (index >= 0 && CandlePeriod.end(grid.getTimeStamp(index), timeFrame) > instant) {
            index--;
        }
        return index;
    }

    /** Vue entre deux index, bornes incluses (voir {@link SliceTimeGrid}). */
    CandleTimeGrid slice(int first, int last) {
        return new CandleTimeGrid(new SliceTimeGrid(grid, first, last + 1), timeFrame);
    }

    /** Vue de {@code serie}, dont les dates sont celles de la grille d'origine, limitée aux dates de cette grille. */
    CandleTimeSerie view(CandleTimeSerie serie) {
        return new SliceCompositeCandleTimeSerie(serie, grid.getTimeStamp(0), grid.getTimeStamp(grid.size() - 1));
    }

    /** Voir {@link TimeGridFactory#union}. */
    public static CandleTimeGrid union(Collection<CandleTimeGrid> grids) {
        return merge(grids, TimeGridFactory::union);
    }

    /** Voir {@link TimeGridFactory#intersection}. */
    public static CandleTimeGrid intersection(Collection<CandleTimeGrid> grids) {
        return merge(grids, TimeGridFactory::intersection);
    }

    /** @throws IllegalArgumentException si les grilles n'ont pas toutes la même unité de temps */
    private static CandleTimeGrid merge(Collection<CandleTimeGrid> grids, Function<Collection<TimeGrid>, TimeGrid> operation) {
        List<TimeFrame> timeFrames = grids.stream().map(CandleTimeGrid::timeFrame).distinct().toList();
        if (timeFrames.size() != 1) {
            log.error("{} invalidArgument reason=singleTimeFrameRequired timeFrames={}", LOG_TAG, timeFrames);
            throw new IllegalArgumentException("Exactly one time frame is required to merge grids, got " + timeFrames);
        }
        return new CandleTimeGrid(operation.apply(grids.stream().map(CandleTimeGrid::grid).toList()), timeFrames.getFirst());
    }
}
