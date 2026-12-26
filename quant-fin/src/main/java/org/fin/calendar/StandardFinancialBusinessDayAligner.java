package org.fin.calendar;

import lombok.Getter;
import org.series.timegrid.TimeFrameAligner;

import java.time.DayOfWeek;
import java.time.ZonedDateTime;
import java.util.function.Predicate;

public class StandardFinancialBusinessDayAligner implements TimeFrameAligner {

    @Getter
    private final DayOfWeek lastDayOfWeek;
    private final Predicate<ZonedDateTime> holidays;

    public StandardFinancialBusinessDayAligner(DayOfWeek endOfWeek) {
        this(endOfWeek, TradingBusinessDayUtil::isFixedHoliday);
    }

    /** @param holidays jours de fermeture de la bourse, hors week-ends */
    public StandardFinancialBusinessDayAligner(DayOfWeek endOfWeek, Predicate<ZonedDateTime> holidays) {
        this.lastDayOfWeek = endOfWeek;
        this.holidays = holidays;
    }

    @Override
    public boolean isValidDay(ZonedDateTime dt) {
        return TradingBusinessDayUtil.isBusinessDay(dt, holidays);
    }

    @Override
    public boolean isValidHour(ZonedDateTime dt) {
        ZonedDateTime start = dt.withHour(9).withMinute(0).withSecond(0).withNano(0);
        ZonedDateTime end = dt.withHour(17).withMinute(0).withSecond(0).withNano(0);
        return !dt.isAfter(end) && !dt.isBefore(start);
    }
}
