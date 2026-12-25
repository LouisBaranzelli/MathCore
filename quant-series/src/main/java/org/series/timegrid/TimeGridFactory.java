package org.series.timegrid;

import org.series.timeserie.TimeFrame;
import org.series.TimeTools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public final class TimeGridFactory {

    private static final Logger log = LoggerFactory.getLogger(TimeGridFactory.class);
    private static final String LOG_TAG = "[TIME GRID FACTORY]";

    private TimeGridFactory() {}


    /**
     * Grille de {@code size} dates valides se terminant au plus tard à {@code end}, en reculant d'un pas de
     * {@code timeFrame} en temps civil dans {@code zoneId} : un pas journalier reste à la même heure locale même
     * quand le jour fait 23 h ou 25 h (changement d'heure).
     */
    public static TimeGrid create
            (long end, int size, Predicate<Long> validDate, TimeFrame timeFrame, ZoneId zoneId) {
        log.trace("{} createStart end={} size={} timeFrame={} zoneId={}", LOG_TAG, end, size, timeFrame, zoneId);
        if (zoneId == null) {
            log.error("{} invalidArgument reason=nullZoneId", LOG_TAG);
            throw new NullPointerException("zoneId must not be null");
        }
        if (size <= 0) {
            log.error("{} invalidArgument reason=nonPositiveSize size={}", LOG_TAG, size);
            throw new IllegalArgumentException("Size must be strictly positive");
        }

        long[] dates = new long[size];
        int index = size - 1;
        ZonedDateTime current = TimeTools.fromLongToZonedDateTime(end, zoneId);

        int maxAttempts = size * 20;
        int attempts = 0;

        while (index >= 0) {
            if (attempts++ > maxAttempts) {
                log.error("{} createFailed reason=tooManyRejectedDates maxAttempts={} remainingSlots={}", LOG_TAG, maxAttempts, index + 1);
                throw new IllegalStateException(
                        String.format("Grid generation aborted: local timeout. Too many dates rejected by the predicate. Remaining slots: %d", index + 1)
                );
            }
            long timestamp = TimeTools.fromZonedDateTimeToLong(current);
            if (validDate.test(timestamp)) {
                dates[index] = timestamp;
                index--;
            }
            current = timeFrame.shiftBackward(current);
        }

        log.debug("{} createCompleted size={} first={} last={} attempts={}", LOG_TAG, size, dates[0], dates[size - 1], attempts);
        return new IrregularTimeGrid(dates);
    }

    public static TimeGrid create
            (long start, long end, Predicate<Long> validDate, TimeFrame timeFrame, ZoneId zoneId) {
        if (start > end){
            log.error("{} invalidArgument reason=startAfterEnd start={} end={}", LOG_TAG, start, end);
            throw new IllegalArgumentException(String.format("start must be before the end, got start: %s and end: %s", start, end));
        }


        int size = TimeTools.getNumberValuesStartingFromEndBetween(start, end, timeFrame, validDate, zoneId); // start included
        return TimeGridFactory.create(end, size, validDate, timeFrame, zoneId);
    }

    /**
     * Grille formée de toutes les dates présentes dans au moins une des grilles, triées et sans doublon.
     * <p>
     * Deux dates ne sont communes que si elles désignent le même instant : des bougies journalières calées sur
     * minuit dans des fuseaux différents doivent d'abord être ramenées à une date commune.
     */
    public static TimeGrid union(Collection<? extends TimeGrid> grids) {
        validateGrids(grids);
        log.trace("{} unionStart grids={}", LOG_TAG, grids.size());
        long[] dates = datesPresentInAtLeast(1, grids);
        log.debug("{} unionCompleted size={}", LOG_TAG, dates.length);
        return new IrregularTimeGrid(dates);
    }

    /**
     * Grille formée des seules dates présentes dans toutes les grilles. Même remarque que pour {@link #union} sur
     * les fuseaux.
     *
     * @throws IllegalArgumentException si les grilles n'ont aucune date commune
     */
    public static TimeGrid intersection(Collection<? extends TimeGrid> grids) {
        validateGrids(grids);
        log.trace("{} intersectionStart grids={}", LOG_TAG, grids.size());
        long[] dates = datesPresentInAtLeast(grids.size(), grids);
        if (dates.length == 0) {
            log.error("{} invalidArgument reason=noCommonDate grids={}", LOG_TAG, grids.size());
            throw new IllegalArgumentException("Time grids have no date in common");
        }
        log.debug("{} intersectionCompleted size={}", LOG_TAG, dates.length);
        return new IrregularTimeGrid(dates);
    }

    /**
     * Dates triées présentes dans au moins {@code minGrids} grilles. Une grille ne contient jamais deux fois la même
     * date : après le tri, le nombre de répétitions d'une date est donc le nombre de grilles qui la contiennent.
     */
    private static long[] datesPresentInAtLeast(int minGrids, Collection<? extends TimeGrid> grids) {
        long[] sorted = grids.stream()
                .flatMapToLong(grid -> IntStream.range(0, grid.size()).mapToLong(grid::getTimeStamp))
                .sorted()
                .toArray();

        long[] kept = new long[sorted.length];
        int size = 0;
        int occurrences = 0;
        for (int i = 0; i < sorted.length; i++) {
            occurrences = i > 0 && sorted[i] == sorted[i - 1] ? occurrences + 1 : 1;
            if (occurrences == minGrids) {
                kept[size++] = sorted[i];
            }
        }
        return Arrays.copyOf(kept, size);
    }

    private static void validateGrids(Collection<? extends TimeGrid> grids) {
        if (grids == null || grids.isEmpty()) {
            log.error("{} invalidArgument reason=nullOrEmptyGrids", LOG_TAG);
            throw new IllegalArgumentException("At least one time grid is required");
        }
        if (grids.stream().anyMatch(Objects::isNull)) {
            log.error("{} invalidArgument reason=nullGrid", LOG_TAG);
            throw new IllegalArgumentException("Time grids cannot contain null");
        }
    }

}
