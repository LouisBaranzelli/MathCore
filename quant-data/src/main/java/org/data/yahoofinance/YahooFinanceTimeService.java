package org.data.yahoofinance;

import org.series.TimeTools;
import org.series.timeserie.TimeFrame;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

public class YahooFinanceTimeService {

    public static long setHourAt(int hour, long datetime, ZoneId zoneId){
        ZonedDateTime zonedDateTime = TimeTools.fromLongToZonedDateTime(datetime, zoneId);
        zonedDateTime = zonedDateTime.withHour(hour).withMinute(0).withMinute(0).withSecond(0).withNano(0);
        return TimeTools.fromZonedDateTimeToLong(zonedDateTime);
    }

    public static long setAtFriday(long datetime, ZoneId zoneId){
        datetime = setHourAt(0, datetime,zoneId);
        ZonedDateTime zonedDateTime = TimeTools.fromLongToZonedDateTime(datetime, zoneId);
        if (zonedDateTime.getDayOfWeek().equals(DayOfWeek.FRIDAY)){
            return datetime;
        }
        zonedDateTime = zonedDateTime.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));
        return TimeTools.fromZonedDateTimeToLong(zonedDateTime);
    }

    public static long setMidnightNextDay(long datetime, ZoneId zoneId){
        ZonedDateTime zonedDateTime = TimeTools.fromLongToZonedDateTime(datetime, zoneId);
        zonedDateTime = zonedDateTime.plusDays(1).truncatedTo(ChronoUnit.DAYS);
        return TimeTools.fromZonedDateTimeToLong(zonedDateTime);
    }

    /**
     * Indique si la bougie est terminée à {@code now}. Une bougie {@code D} l'est à minuit, heure locale, le lendemain ;
     * une bougie {@code WK}, datée du vendredi, le samedi à minuit ; une bougie intraday à la fin de son intervalle.
     *
     * @param timestamp date de la bougie en heure locale, telle que la donne {@link YahooFinanceLoader}
     */
    static boolean isClosed(long timestamp, TimeFrame timeFrame, ZoneId zoneId, long now) {
        long end = switch (timeFrame) {
            case D, WK -> setMidnightNextDay(timestamp, zoneId);
            case MI, MI5, MI15, MI30, HR -> timestamp + TimeTools.fromDurationToLong(timeFrame.getDuration());
        };
        return end <= now;
    }

}
