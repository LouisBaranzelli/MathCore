package org.series.timegrid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Vue sur une plage contiguë d'une grille existante, sans copie des dates. L'ordre strictement croissant est
 * hérité de la source.
 */
public final class SliceTimeGrid implements TimeGrid {

    private static final Logger log = LoggerFactory.getLogger(SliceTimeGrid.class);
    private static final String LOG_TAG = "[SLICE TIME GRID]";

    private final TimeGrid source;
    private final int offset;
    private final int size;

    /**
     * @param source      grille d'origine
     * @param start       index de départ (inclus)
     * @param endExcluded index de fin (exclu)
     */
    public SliceTimeGrid(TimeGrid source, int start, int endExcluded) {
        if (source == null) {
            log.error("{} invalidArgument reason=nullSource", LOG_TAG);
            throw new IllegalArgumentException("Source time grid cannot be null");
        }
        if (start < 0 || endExcluded <= start || endExcluded > source.size()) {
            log.error("{} invalidArgument reason=invalidBoundaries start={} endExcluded={} sourceSize={}", LOG_TAG, start, endExcluded, source.size());
            throw new IndexOutOfBoundsException(
                    String.format("Invalid slice boundaries: start=%d, end=%d, sourceSize=%d", start, endExcluded, source.size())
            );
        }

        this.size = endExcluded - start;

        // Aplatissement : une vue de vue pointe directement sur la grille d'origine.
        if (source instanceof SliceTimeGrid parentSlice) {
            this.source = parentSlice.source;
            this.offset = parentSlice.offset + start;
        } else {
            this.source = source;
            this.offset = start;
        }
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public long getTimeStamp(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + " out of bounds for slice of size " + size);
        }
        return source.getTimeStamp(offset + index);
    }

    /** Recherche déléguée à la source, puis ramenée aux index et aux bornes de la vue. */
    @Override
    public int floorIndex(long timestamp) {
        int index = source.floorIndex(timestamp) - offset;
        return index < 0 ? -1 : Math.min(index, size - 1);
    }
}
