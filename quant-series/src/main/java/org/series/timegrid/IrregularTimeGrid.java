package org.series.timegrid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

public class IrregularTimeGrid implements TimeGrid {

    private static final Logger log = LoggerFactory.getLogger(IrregularTimeGrid.class);
    private static final String LOG_TAG = "[IRREGULAR TIME GRID]";

    private final long[] timestamps;
/*
  * NOTE D'ARCHITECTURE & PERFORMANCE :
            L'utilisation de l'interface TimeGrid permet d'évoluer vers des implémentations
            sans stockage de tableau physique (O(1) mémoire). Par exemple, une implémentation
            calculant mathématiquement les timestamps par sauts cycliques de week-ends,
            complétée par une micro-table de sauts (indexée) pour les jours fériés.
 */

    public IrregularTimeGrid(long[] timestamps) {
        this.validate(timestamps);
        this.timestamps = timestamps.clone();
    }

    @Override
    public int size() {
        return timestamps.length;
    }

    @Override
    public long getTimeStamp(int index) {
        return timestamps[index];
    }

    /** Recherche dichotomique en O(log n) : la validation garantit des dates strictement croissantes. */
    @Override
    public int floorIndex(long timestamp) {
        int index = Arrays.binarySearch(timestamps, timestamp);
        // Date absente : binarySearch renvoie -(pointInsertion) - 1, et la date précédente est à pointInsertion - 1.
        return index >= 0 ? index : -index - 2;
    }

    public void validate(long[] values) {
        if (values == null || values.length == 0) {
            log.error("{} invalidArgument reason=nullOrEmptyTimestamps", LOG_TAG);
            throw new IllegalArgumentException("Time serie cannot be empty");
        }

        for (int i = 0; i < values.length; i++) {
            if (i > 0 && values[i] <= values[i - 1]) {
                log.error("{} invalidArgument reason=notStrictlyIncreasing index={} previous={} current={}", LOG_TAG, i, values[i - 1], values[i]);
                throw new IllegalArgumentException("Timestamps must be strictly increasing. Violation at index " + i);
            }
        }
    }
}
