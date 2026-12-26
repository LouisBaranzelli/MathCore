package org.fin.loading;

import org.fin.calendar.AlignerService;
import org.fin.candles.Candle;
import org.fin.instruments.Instrument;
import org.math.vector.Vector;
import org.series.TimeTools;
import org.series.timegrid.TimeFrameAligner;
import org.series.timeserie.TimeFrame;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Loader de test qui sert des clôtures choisies par instrument et unité de temps. Les valeurs sont posées, dans
 * l'ordre, sur les dates valides de la grille de l'instrument (jours ouvrés, alignement de {@link AlignerService}) :
 * après chargement, la série de clôtures du contexte est exactement le vecteur fourni, sans filtrage ni imputation.
 * Bougies plates : open = high = low = close, volume nul.
 */
public final class VectorDataLoader implements DataLoader {

    private record Key(Instrument instrument, TimeFrame timeFrame) {
    }

    private final Map<Key, double[]> closes = new HashMap<>();

    /** Enregistre les clôtures servies pour {@code instrument} sur {@code timeFrame}. */
    public VectorDataLoader put(Instrument instrument, TimeFrame timeFrame, Vector values) {
        Objects.requireNonNull(instrument, "instrument must not be null");
        Objects.requireNonNull(timeFrame, "timeFrame must not be null");
        Objects.requireNonNull(values, "values must not be null");
        closes.put(new Key(instrument, timeFrame), values.toArray());
        return this;
    }

    /**
     * @throws LoadingException si aucune série n'est enregistrée, ou si le nombre de valeurs diffère du nombre de
     *                          dates valides dans [start, end] (voir {@link #startFor} pour choisir start)
     */
    @Override
    public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) throws LoadingException {
        double[] values = closes.get(new Key(instrument, timeFrame));
        if (values == null) {
            throw new LoadingException("no vector for " + instrument.getTicker() + " " + timeFrame);
        }
        List<Long> dates = validDates(instrument, timeFrame, start, end);
        if (dates.size() != values.length) {
            throw new LoadingException(String.format("%s %s: %d values for %d valid dates",
                    instrument.getTicker(), timeFrame, values.length, dates.size()));
        }
        List<Candle> candles = new ArrayList<>(values.length);
        for (int i = 0; i < values.length; i++) {
            candles.add(Candle.ofAny(instrument, dates.get(i), values[i], values[i], values[i], values[i], 0.0));
        }
        return candles;
    }

    /** Dates valides de la grille de {@code instrument} dans [start, end], croissantes. */
    public static List<Long> validDates(Instrument instrument, TimeFrame timeFrame, long start, long end) {
        ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
        TimeFrameAligner aligner = AlignerService.get(instrument);
        Predicate<Long> valid = AlignerService.getValidDatePredicateBasedOnAligner(instrument, timeFrame);
        List<Long> dates = new ArrayList<>();
        ZonedDateTime cursor = aligner.alignFloor(TimeTools.fromLongToZonedDateTime(end, zoneId), timeFrame);
        while (TimeTools.fromZonedDateTimeToLong(cursor) >= start) {
            long timestamp = TimeTools.fromZonedDateTimeToLong(cursor);
            if (valid.test(timestamp)) {
                dates.add(timestamp);
            }
            cursor = timeFrame.shiftBackward(cursor);
        }
        Collections.reverse(dates);
        return dates;
    }

    /** Début tel que [start, end] contienne exactement {@code count} dates valides : la {@code count}-ième en partant de la fin. */
    public static long startFor(Instrument instrument, TimeFrame timeFrame, long end, int count) {
        ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
        TimeFrameAligner aligner = AlignerService.get(instrument);
        Predicate<Long> valid = AlignerService.getValidDatePredicateBasedOnAligner(instrument, timeFrame);
        ZonedDateTime cursor = aligner.alignFloor(TimeTools.fromLongToZonedDateTime(end, zoneId), timeFrame);
        int found = 0;
        long timestamp = TimeTools.fromZonedDateTimeToLong(cursor);
        while (found < count) {
            timestamp = TimeTools.fromZonedDateTimeToLong(cursor);
            if (valid.test(timestamp)) {
                found++;
            }
            cursor = timeFrame.shiftBackward(cursor);
        }
        return timestamp;
    }

    @Override
    public String getLabel() {
        return "vector Dataloader";
    }

    @Override
    public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> candles) {
    }
}
