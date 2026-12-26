package org.data.csv;

import org.fin.calendar.AlignerService;
import org.fin.candles.Candle;
import org.fin.instruments.Instrument;
import org.series.TimeTools;
import org.series.timegrid.TimeFrameAligner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/** Construit des bougies hebdomadaires à partir de bougies journalières. */
final class WeeklyCandleAggregator {

    private static final Logger log = LoggerFactory.getLogger(WeeklyCandleAggregator.class);
    private static final String LOG_TAG = "[WEEKLY CANDLE AGGREGATOR]";

    private WeeklyCandleAggregator() {
    }

    /**
     * Regroupe les bougies par semaine : première ouverture, plus haut, plus bas, dernière clôture, somme des volumes. La
     * semaine est datée du vendredi, même férié (voir {@link TimeFrameAligner#alignFloor}).
     * <p>
     * Une semaine sans la bougie de son dernier jour ouvré est absente du résultat : sa clôture n'est pas connue. Un autre
     * jour manquant est seulement signalé dans les logs, car il peut s'agir d'un jour férié absent du calendrier. Les
     * bougies datées d'un jour non ouvré sont ignorées.
     *
     * @param daily bougies journalières triées par date, en heure locale de {@code instrument}
     */
    static List<Candle> aggregate(List<Candle> daily, Instrument instrument) {
        log.trace("{} aggregateStart ticker={} size={}", LOG_TAG, instrument.getTicker(), daily.size());
        ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
        TimeFrameAligner aligner = AlignerService.get(instrument);

        Map<LocalDate, List<Candle>> weeks = new TreeMap<>();
        for (Candle candle : daily) {
            ZonedDateTime day = TimeTools.fromLongToZonedDateTime(candle.timestamp(), zoneId);
            if (aligner.isValidDay(day)) {
                LocalDate endOfWeek = day.toLocalDate().with(TemporalAdjusters.nextOrSame(aligner.getLastDayOfWeek()));
                weeks.computeIfAbsent(endOfWeek, key -> new ArrayList<>()).add(candle);
            }
        }

        List<Candle> weekly = new ArrayList<>(weeks.size());
        int partialWeeks = 0;
        for (Map.Entry<LocalDate, List<Candle>> week : weeks.entrySet()) {
            ZonedDateTime endOfWeek = week.getKey().atStartOfDay(zoneId);
            List<Candle> days = week.getValue();
            LocalDate lastDay = TimeTools.fromLongToZonedDateTime(days.getLast().timestamp(), zoneId).toLocalDate();
            if (!lastDay.equals(aligner.ensureValidDayGoingBack(endOfWeek).toLocalDate())) {
                log.debug("{} weekSkipped reason=noLastBusinessDay ticker={} week={} lastDay={}", LOG_TAG, instrument.getTicker(), week.getKey(), lastDay);
                continue;
            }
            if (days.size() < businessDays(endOfWeek, aligner)) {
                partialWeeks++;
            }
            weekly.add(merge(days, TimeTools.fromZonedDateTimeToLong(endOfWeek), instrument));
        }
        if (partialWeeks > 0) {
            log.warn("{} partialWeeks ticker={} partial={} size={}", LOG_TAG, instrument.getTicker(), partialWeeks, weekly.size());
        }
        log.debug("{} aggregateCompleted ticker={} size={}", LOG_TAG, instrument.getTicker(), weekly.size());
        return weekly;
    }

    /** Nombre de jours ouvrés dans les 7 jours qui se terminent à {@code endOfWeek}. */
    private static int businessDays(ZonedDateTime endOfWeek, TimeFrameAligner aligner) {
        int count = 0;
        for (int i = 0; i < 7; i++) {
            count += aligner.isValidDay(endOfWeek.minusDays(i)) ? 1 : 0;
        }
        return count;
    }

    private static Candle merge(List<Candle> days, long timestamp, Instrument instrument) {
        return Candle.ofPrice(instrument, timestamp,
                days.getFirst().open(),
                days.stream().mapToDouble(Candle::high).max().orElseThrow(),
                days.stream().mapToDouble(Candle::low).min().orElseThrow(),
                days.getLast().close(),
                days.stream().mapToDouble(Candle::volume).sum());
    }
}
