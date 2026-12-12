package org.series.timeserie;

import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public final class SliceDoubleTimeSerie implements DoubleTimeSerie {
    private static final Logger log = LoggerFactory.getLogger(SliceDoubleTimeSerie.class);
    private static final String LOG_TAG = "[SLICE DOUBLE TIME SERIE]";

    private final DoubleTimeSerie source;
    private final int startIndex;
    private final int length;

        /**
         * Crée une tranche de la série temporelle source entre start (inclus) et end (exclu).
         *
         * @param source     La série temporelle d'origine
         * @param startIndex      L'index de départ (inclus)
         * @param endIndexExcluded        L'index de fin (exclu)
         */
        public SliceDoubleTimeSerie(DoubleTimeSerie source, int startIndex, int endIndexExcluded) {
            if (source == null) {
                log.error("{} invalidArgument reason=nullSource", LOG_TAG);
                throw new IllegalArgumentException("Source time serie cannot be null");
            }


            this.length = endIndexExcluded - startIndex;

            if (startIndex < 0 || this.length <= 0 || endIndexExcluded > source.size()) {
                log.error("{} invalidArgument reason=invalidBounds start={} end={} sourceSize={}", LOG_TAG, startIndex, endIndexExcluded, source.size());
                throw new IndexOutOfBoundsException(
                        String.format("Invalid slice boundaries: start=%d, end=%d, sourceSize=%d",
                                startIndex, endIndexExcluded, source.size())
                );
            }

            this.source = source;
            this.startIndex = startIndex;
        }


        @Override
    public double getValue(int index) {
        if (index < 0 || index >= length) throw new IndexOutOfBoundsException();
        return source.getValue(startIndex + index);
    }

    @Override
    public long getTimestamp(int index) {
        if (index < 0 || index >= length) throw new IndexOutOfBoundsException();
        return source.getTimestamp(startIndex + index);
    }

    @Override
    public Vector toVector() {
        if (length == 0) {
            log.error("{} invalidState reason=emptySlice", LOG_TAG);
            throw new IllegalStateException("Cannot convert an empty slice to a Vector (Vector requires at least 1 dimension)");
        }
        double[] copyNonRecurssive = new double[length];
        for (int i=startIndex; i < startIndex + length; i++){
            copyNonRecurssive[i - startIndex] = source.getValue(i );
        }
        return new ArrayVector(copyNonRecurssive);
    }

    @Override
    public int size() {
        return length;
    }
}
