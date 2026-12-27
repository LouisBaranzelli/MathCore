package org.series.timeserie;

import org.series.InvalidTimeSerieException;
import org.series.TimeTools;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.function.Predicate;

public class TimeSeriesFactory {

    private static final Logger log = LoggerFactory.getLogger(TimeSeriesFactory.class);
    private static final String LOG_TAG = "[TIME SERIES FACTORY]";

    /**
     * Crée une Time Serie en prenant la dernière valeur temporelle comme référence, avec une fréquence de données: timeFrame
     * modulé par le prédicate.
     * @param observations
     * @param imputationStrategy
     * @param timeFrame
     * @param timeGridValidDatePredicate
     * @return
     * @throws InvalidTimeSerieException
     */
    public static DoubleTimeSerie create(Observation[] observations, ImputationStrategy imputationStrategy, TimeFrame timeFrame, Predicate<Long> timeGridValidDatePredicate) throws InvalidTimeSerieException {

        Long lastZoneDateTime = getLastZoneDateTime(observations);
        Long firstZoneDateTime = getFirstZoneDateTime(observations);
        log.trace("{} createStart size={} timeFrame={} start={} end={}", LOG_TAG, observations.length, timeFrame, firstZoneDateTime, lastZoneDateTime);
        ZoneId zoneId = observations[0].getZoneId();
        if (!Arrays.stream(observations).allMatch(o -> zoneId.equals(o.getZoneId()))){
            log.error("{} invalidArgument reason=mixedZoneIds", LOG_TAG);
            throw new RuntimeException("All the observation must have the same ID zone");
        }
//        l'heure de la derniere observation est à 9h ...
//            voir en vrai a quoi elle correspond dans la realité (jour)
//                probleme est que je regeupere ce 9h pour retrancher 24h
//        et avoir un timegrid basé sur 9h au lieu de 00h00 qui est l'heur que j'utilise pour les time frame day de la journée considérée
        TimeGrid timeGrid = TimeGridFactory.create(firstZoneDateTime, lastZoneDateTime, timeGridValidDatePredicate, timeFrame, zoneId);
        TimeSeriesAligner timeSeriesAligner = new TimeSeriesAligner(imputationStrategy);
        DoubleTimeSerie result = timeSeriesAligner.align(observations, timeGrid);
        log.debug("{} createCompleted observations={} size={} timeFrame={}", LOG_TAG, observations.length, result.size(), timeFrame);
        return result;
    }

    public static DoubleTimeSerie create(Observation[] observations, ImputationStrategy imputationStrategy, TimeFrame timeFrame, int size, Predicate<Long> validDate) throws InvalidTimeSerieException {

        Long lastZoneDateTime = getLastZoneDateTime(observations);
        log.trace("{} createStart size={} timeFrame={} targetSize={} end={}", LOG_TAG, observations.length, timeFrame, size, lastZoneDateTime);
        TimeGrid timeGrid = TimeGridFactory.create(lastZoneDateTime, size, validDate, timeFrame, observations[0].getZoneId());
        TimeSeriesAligner timeSeriesAligner = new TimeSeriesAligner(imputationStrategy);
        DoubleTimeSerie result = timeSeriesAligner.align(observations, timeGrid);
        log.debug("{} createCompleted observations={} size={} timeFrame={}", LOG_TAG, observations.length, result.size(), timeFrame);
        return result;
    }

    private static Long getLastZoneDateTime(Observation[] observations) throws InvalidTimeSerieException {
        if (observations == null) {
            log.error("{} invalidArgument reason=nullObservations", LOG_TAG);
            throw new IllegalArgumentException("Observations cannot be null");
        }
        if (observations.length == 0){
            log.error("{} invalidArgument reason=emptyObservations", LOG_TAG);
            throw new InvalidTimeSerieException("Observations array cannot be empty");
        }

        return Arrays.stream(observations)
                .map(Observation::getDateTime
                )
                .max(Comparator.naturalOrder())
                .orElseThrow(() -> new InvalidTimeSerieException("..."));
    }

    private static Long getFirstZoneDateTime(Observation[] observations) throws InvalidTimeSerieException {
        if (observations == null) {
            log.error("{} invalidArgument reason=nullObservations", LOG_TAG);
            throw new IllegalArgumentException("Observations cannot be null");
        }
        if (observations.length == 0){
            log.error("{} invalidArgument reason=emptyObservations", LOG_TAG);
            throw new InvalidTimeSerieException("Observations array cannot be empty");
        }

        return Arrays.stream(observations)
                .map(Observation::getDateTime)
                .min(Comparator.naturalOrder())
                .orElseThrow(() -> new InvalidTimeSerieException("..."));
    }
}
