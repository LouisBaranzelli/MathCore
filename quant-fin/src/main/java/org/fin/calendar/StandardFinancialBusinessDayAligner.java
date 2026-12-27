package org.fin.calendar;

import lombok.Getter;
import org.series.timegrid.TimeFrameAligner;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.function.Predicate;

public class StandardFinancialBusinessDayAligner implements TimeFrameAligner {

    @Getter
    private final DayOfWeek lastDayOfWeek;
    private final Predicate<ZonedDateTime> holidays;
    private final MarketHours hours;

    public StandardFinancialBusinessDayAligner(DayOfWeek endOfWeek) {
        this(endOfWeek, TradingBusinessDayUtil::isFixedHoliday, MarketHours.CONTINENTAL_EUROPE);
    }

    /**
     * @param holidays jours de fermeture de la bourse, hors week-ends
     * @param hours séance de la bourse, dans le fuseau des dates à aligner
     */
    public StandardFinancialBusinessDayAligner(DayOfWeek endOfWeek, Predicate<ZonedDateTime> holidays, MarketHours hours) {
        this.lastDayOfWeek = endOfWeek;
        this.holidays = holidays;
        this.hours = hours;
    }

    @Override
    public boolean isValidDay(ZonedDateTime dt) {
        return TradingBusinessDayUtil.isBusinessDay(dt, holidays);
    }

    @Override
    public boolean isValidHour(ZonedDateTime dt) {
        return hours.contains(dt.toLocalTime());
    }

    /** Les bougies se comptent depuis l'ouverture : 9 h 30, 10 h 30... en {@code HR} à New York. */
    @Override
    public LocalTime getIntradayOrigin() {
        return hours.opening();
    }
}
