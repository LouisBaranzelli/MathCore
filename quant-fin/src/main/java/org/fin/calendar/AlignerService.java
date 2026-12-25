package org.fin.calendar;

import org.fin.instruments.Instrument;
import org.series.TimeTools;
import org.series.timegrid.TimeFrameAligner;
import org.series.timeserie.TimeFrame;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.util.Objects;
import java.util.function.Predicate;

public class AlignerService {

    public static TimeFrameAligner get(Instrument instrument){
        return new StandardFinancialBusinessDayAligner(DayOfWeek.FRIDAY);
    }

    public static Predicate<Long> getValidDatePredicateBasedOnAligner(Instrument instrument, TimeFrame timeFrame){
        return getValidDatePredicateBasedOnAligner(instrument, timeFrame, instrument.getZoneIdEnum().getZoneId());
    }

    /** Variante pour des dates lues dans {@code zoneId} plutôt que dans le fuseau de l'instrument. */
    public static Predicate<Long> getValidDatePredicateBasedOnAligner(Instrument instrument, TimeFrame timeFrame, ZoneId zoneId){
        TimeFrameAligner timeFrameAligner = AlignerService.get(instrument);
        return (Long date) -> Objects.equals(
                TimeTools.fromLongToZonedDateTime(date, zoneId), timeFrameAligner.alignFloor(TimeTools.fromLongToZonedDateTime(date, zoneId), timeFrame)
        );
    }
}
