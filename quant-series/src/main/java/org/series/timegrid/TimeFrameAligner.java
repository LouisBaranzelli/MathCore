package org.series.timegrid;

import org.series.timeserie.TimeFrame;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;


public interface TimeFrameAligner {

    default ZonedDateTime alignFloor(ZonedDateTime dateTime, TimeFrame timeFrame) {
        ZonedDateTime truncated = dateTime.truncatedTo(ChronoUnit.SECONDS);

        return switch (timeFrame) {
            case MI  -> this.alignIntraday(truncated, 60);
            case MI5 -> this.alignIntraday(truncated, 5*60);
            case MI15-> this.alignIntraday(truncated, 15*60);
            case MI30-> this.alignIntraday(truncated, 30*60);
            case HR  -> this.alignIntraday(truncated, 60*60);
            case D   -> this.alignDay(truncated);
            case WK  -> this.alignWeek(truncated);
        };
    }

    default ZonedDateTime alignCeil(ZonedDateTime dateTime, TimeFrame timeFrame) {

                ZonedDateTime floor = alignFloor(dateTime, timeFrame);
                ZonedDateTime truncated = dateTime.truncatedTo(ChronoUnit.SECONDS);
                if (floor.equals(truncated)) {
                    return floor;
                }

                ZonedDateTime ceil;

                if (timeFrame.equals(TimeFrame.D) || timeFrame.equals(TimeFrame.WK)){
                   ceil = ensureValidDayGoingForward(floor.plusDays(1));
                   /*
                   pour des raison de perfs je ne diminue pas le step à moins de 15 min
                   a condition que les premières heures valides ne soient pas batardes (ex 9h05)
                   */
//                   ceil = ensureValidHourGoingForward(ceil, 15 * 60);
                } else {
                    int minutesAmout = (int) (timeFrame == TimeFrame.HR ? 60 : timeFrame.getStepAmount());
                    ceil = floor.plusMinutes(minutesAmout);
                    if (!isValidHour(ceil)){
                        //trop tard dans une journée valide
                        ceil = ceil.toLocalDate().plusDays(1).atStartOfDay(ceil.getZone());
                        ceil = ensureValidDayGoingForward(ceil);
                        ceil = ensureValidHourGoingForward(ceil, (int) timeFrame.getStepAmount() * 60);
                    }

                }
                return ceil;
    }


    /** @param seconds durée de l'intervalle */
    private ZonedDateTime alignIntraday(ZonedDateTime dt, int seconds) {
        ZonedDateTime candidate = isValidDay(dt) ? dt : lastIntervalOfPreviousValidDay(dt, seconds);
        return ensureValidHourGoingBack(floorToInterval(candidate, seconds), seconds);
    }

    private ZonedDateTime floorToInterval(ZonedDateTime dt, int seconds) {
        long sinceOrigin = ChronoUnit.SECONDS.between(getIntradayOrigin(), dt.toLocalTime());
        return dt.minusSeconds(Math.floorMod(sinceOrigin, seconds));
    }

    private ZonedDateTime lastIntervalOfPreviousValidDay(ZonedDateTime dt, int seconds) {
        return floorToInterval(ensureValidDayGoingBack(dt).plusDays(1).minusSeconds(seconds), seconds);
    }

    private ZonedDateTime alignDay(ZonedDateTime dt) {

        ZonedDateTime midnight = dt.with(LocalTime.MIDNIGHT);
        if (!isValidDay(dt)) {
            return ensureValidDayGoingBack(dt);
        }
        return midnight;
    }

    /**
     * Une semaine est toujours datée de {@link #getLastDayOfWeek}, même férié : ses dates restent espacées de 7 jours et
     * ne dépendent pas du calendrier.
     */
    private ZonedDateTime alignWeek(ZonedDateTime dt) {
        return dt.with(LocalTime.MIDNIGHT).with(TemporalAdjusters.previousOrSame(getLastDayOfWeek()));
    }


    default DayOfWeek getLastDayOfWeek(){
        return DayOfWeek.SUNDAY;
    }

    boolean isValidDay(ZonedDateTime dt);
    /**
     * Retourne un jour valide à minuit.
     * @param dt
     * @return
     */
    default ZonedDateTime ensureValidDayGoingBack(ZonedDateTime dt){
        ZonedDateTime current = dt;
        while (!isValidDay(current)) {
            current = current.minusDays(1).with(LocalTime.MIDNIGHT);
        }
        return current;
    }

    default ZonedDateTime ensureValidDayGoingForward(ZonedDateTime dt){
        ZonedDateTime current = dt;
        while (!isValidDay(current)) {
            current = current.toLocalDate()
                    .plusDays(1)
                    .atStartOfDay(current.getZone());
        }
        return current;
    }

    default ZonedDateTime ensureValidHourGoingBack(ZonedDateTime dt, int seconds){
        ZonedDateTime current = dt;
        while (!isValidHour(current)) {
            current = current.minusSeconds(seconds);
            if (!isValidDay(current)){
                current = lastIntervalOfPreviousValidDay(current, seconds);
            }
        }
        return current;
    }

    default ZonedDateTime ensureValidHourGoingForward(ZonedDateTime dt, int seconds){
        ZonedDateTime current = dt;
        while (!isValidHour(current)) {
            current = current.plusSeconds(seconds);
            if (!isValidDay(current)){
                current = ensureValidDayGoingForward(current);
            }
        }
        return current;
    }

    boolean isValidHour(ZonedDateTime dt);

    /**
     * Heure locale depuis laquelle se comptent les intervalles intraday. Avec 9 h 30, les intervalles {@code HR} commencent à
     * 9 h 30, 10 h 30...
     */
    default LocalTime getIntradayOrigin() {
        return LocalTime.MIDNIGHT;
    }

}