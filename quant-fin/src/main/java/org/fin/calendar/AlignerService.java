package org.fin.calendar;

import org.fin.instruments.Country;
import org.fin.instruments.GeographicInstrument;
import org.fin.instruments.Instrument;
import org.series.TimeTools;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeFrameAligner;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.series.timeserie.TimeFrame;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public class AlignerService {

    /** Aligneur qui suit les jours de fermeture et les horaires de la bourse de {@code instrument}. */
    public static TimeFrameAligner get(Instrument instrument){
        return new StandardFinancialBusinessDayAligner(DayOfWeek.FRIDAY, holidaysOf(instrument), hoursOf(instrument));
    }

    /** Un instrument sans pays garde les fériés fixes communs. */
    private static Predicate<ZonedDateTime> holidaysOf(Instrument instrument){
        return instrument instanceof GeographicInstrument geographic
                ? holidaysOf(geographic.getCountry())
                : TradingBusinessDayUtil::isFixedHoliday;
    }

    /** Sans cas par défaut : ajouter un pays oblige à choisir son calendrier. */
    static Predicate<ZonedDateTime> holidaysOf(Country country){
        return switch (country) {
            case US -> UsMarketHolidays::isHoliday;
            case CA -> CanadaMarketHolidays::isHoliday;
            case GB -> UkMarketHolidays::isHoliday;
            case NL -> NetherlandsMarketHolidays::isHoliday;
            case DE -> GermanyMarketHolidays::isHoliday;
            case IT -> ItalyMarketHolidays::isHoliday;
            case CH -> SwitzerlandMarketHolidays::isHoliday;
            case FR, ES, BE -> EuropeanMarketHolidays::isHoliday;
        };
    }

    /** Un instrument sans pays garde les horaires d'Europe continentale. */
    private static MarketHours hoursOf(Instrument instrument){
        return instrument instanceof GeographicInstrument geographic
                ? hoursOf(geographic.getCountry())
                : MarketHours.CONTINENTAL_EUROPE;
    }

    /** Sans cas par défaut : ajouter un pays oblige à choisir ses horaires. */
    static MarketHours hoursOf(Country country){
        return switch (country) {
            case US, CA -> MarketHours.NORTH_AMERICA;
            case GB -> MarketHours.LONDON;
            case CH -> MarketHours.SWITZERLAND;
            case FR, DE, IT, ES, BE, NL -> MarketHours.CONTINENTAL_EUROPE;
        };
    }

    public static Predicate<Long> getValidDatePredicateBasedOnAligner(Instrument instrument, TimeFrame timeFrame){
        ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
        TimeFrameAligner timeFrameAligner = AlignerService.get(instrument);
        return (Long date) -> Objects.equals(
                TimeTools.fromLongToZonedDateTime(date, zoneId), timeFrameAligner.alignFloor(TimeTools.fromLongToZonedDateTime(date, zoneId), timeFrame)
        );
    }

    /**
     * Dates théoriques des bougies de {@code instrument} entre {@code start} et {@code end}, en dates communes à tous
     * les fuseaux (voir {@link CandleTimestamps}). Elles viennent du calendrier, pas des données : une bougie absente
     * des données reste donc une date à compléter.
     */
    public static TimeGrid getExpectedGrid(Instrument instrument, TimeFrame timeFrame, long start, long end){
        ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
        TimeFrameAligner aligner = AlignerService.get(instrument);
        long roundStart = TimeTools.fromZonedDateTimeToLong(aligner.alignCeil(TimeTools.fromLongToZonedDateTime(start, zoneId), timeFrame));
        long roundEnd = TimeTools.fromZonedDateTimeToLong(aligner.alignFloor(TimeTools.fromLongToZonedDateTime(end, zoneId), timeFrame));
        TimeGrid local = TimeGridFactory.create(roundStart, roundEnd, getValidDatePredicateBasedOnAligner(instrument, timeFrame), timeFrame, zoneId);
        return new IrregularTimeGrid(IntStream.range(0, local.size())
                .mapToLong(i -> CandleTimestamps.toCommonTimestamp(local.getTimeStamp(i), timeFrame, zoneId))
                .toArray());
    }
}
