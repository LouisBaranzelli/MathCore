package org.fin.context;

import org.fin.calendar.CandleTimestamps;
import org.fin.calendar.FinancialTimeFrameAligner;

import org.series.TimeTools;
import org.series.timeserie.TimeFrame;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * Période calendaire couverte par une bougie, indépendamment de la date qui l'étiquette.
 * L'étiquette n'est pas toujours l'ouverture : une bougie hebdomadaire est datée du vendredi
 * (voir {@link FinancialTimeFrameAligner}). On suppose seulement que l'étiquette tombe dans la période.
 * Intraday : [t, t + durée[ ; jour : le jour civil de t ; semaine : la semaine lundi-lundi contenant t.
 * <p>
 * Jours et semaines sont lus en UTC, comme leurs étiquettes (voir {@link CandleTimestamps}) : une coupure sépare ainsi
 * tous les instruments à la même bougie, quel que soit leur fuseau. Limite : la séance doit tenir dans le jour UTC. C'est
 * faux à Sydney l'été, où elle ouvre à 23 h UTC la veille : une bougie peut être classée après une coupure tombée
 * pendant sa première heure.
 */
final class CandlePeriod {

    private CandlePeriod() {
    }

    /** Début de la période (epoch secondes). */
    static long start(long timestamp, TimeFrame timeFrame) {
        return TimeTools.fromZonedDateTimeToLong(startOf(timestamp, timeFrame));
    }

    /** Fin exclue de la période (epoch secondes). */
    static long end(long timestamp, TimeFrame timeFrame) {
        ZonedDateTime start = startOf(timestamp, timeFrame);
        return TimeTools.fromZonedDateTimeToLong(switch (timeFrame) {
            case D -> start.plusDays(1);
            case WK -> start.plusWeeks(1);
            default -> start.plus(timeFrame.getDuration());
        });
    }

    private static ZonedDateTime startOf(long timestamp, TimeFrame timeFrame) {
        ZonedDateTime label = TimeTools.fromLongToZonedDateTime(timestamp, ZoneOffset.UTC);
        return switch (timeFrame) {
            case D -> label.with(LocalTime.MIDNIGHT);
            case WK -> label.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).with(LocalTime.MIDNIGHT);
            default -> label;
        };
    }
}
