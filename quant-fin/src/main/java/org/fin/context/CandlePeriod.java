package org.fin.context;

import org.fin.calendar.FinancialTimeFrameAligner;

import org.series.TimeTools;
import org.series.timeserie.TimeFrame;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * Période calendaire couverte par une bougie, indépendamment de la date qui l'étiquette.
 * L'étiquette n'est pas toujours l'ouverture : une bougie hebdomadaire est datée du vendredi
 * (voir {@link FinancialTimeFrameAligner}). On suppose seulement que l'étiquette tombe dans la période.
 * Intraday : [t, t + durée[ ; jour : le jour civil de t ; semaine : la semaine lundi-lundi contenant t.
 */
final class CandlePeriod {

    private CandlePeriod() {
    }

    /** Début de la période (epoch secondes). */
    static long start(long timestamp, TimeFrame timeFrame, ZoneId zoneId) {
        return TimeTools.fromZonedDateTimeToLong(startOf(timestamp, timeFrame, zoneId));
    }

    /** Fin exclue de la période (epoch secondes). */
    static long end(long timestamp, TimeFrame timeFrame, ZoneId zoneId) {
        ZonedDateTime start = startOf(timestamp, timeFrame, zoneId);
        return TimeTools.fromZonedDateTimeToLong(switch (timeFrame) {
            case D -> start.plusDays(1);
            case WK -> start.plusWeeks(1);
            default -> start.plus(timeFrame.getDuration());
        });
    }

    private static ZonedDateTime startOf(long timestamp, TimeFrame timeFrame, ZoneId zoneId) {
        ZonedDateTime label = TimeTools.fromLongToZonedDateTime(timestamp, zoneId);
        return switch (timeFrame) {
            case D -> label.with(LocalTime.MIDNIGHT);
            case WK -> label.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).with(LocalTime.MIDNIGHT);
            default -> label;
        };
    }
}
