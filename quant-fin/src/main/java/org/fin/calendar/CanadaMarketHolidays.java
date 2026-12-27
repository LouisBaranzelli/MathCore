package org.fin.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * Jours de fermeture complète de la Bourse de Toronto (TSX), à ne pas confondre avec les jours fériés fédéraux : la
 * bourse ferme au Civic Holiday d'août, mais ouvre le lundi de Pâques, le 30 septembre et le 11 novembre.
 * <p>
 * Un férié à date fixe tombant un week-end est reporté aux jours ouvrés suivants. La séance écourtée du 24 décembre
 * (clôture à 13 h) est un jour de bourse normal ici. Family Day n'existe que depuis 2008.
 */
public final class CanadaMarketHolidays {

    private static final int FIRST_FAMILY_DAY_YEAR = 2008;

    private CanadaMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de Toronto. */
    public static boolean isHoliday(ZonedDateTime dt) {
        return isHoliday(dt.toLocalDate());
    }

    /** Indique si la bourse est fermée pour un jour férié. Un week-end ordinaire n'est pas un jour férié. */
    public static boolean isHoliday(LocalDate date) {
        int year = date.getYear();
        return date.equals(HolidayRules.weekendToMonday(LocalDate.of(year, Month.JANUARY, 1)))
                || (year >= FIRST_FAMILY_DAY_YEAR && date.equals(HolidayRules.nthWeekday(year, Month.FEBRUARY, 3, DayOfWeek.MONDAY))) // Family Day
                || HolidayRules.isGoodFriday(date)
                || date.equals(LocalDate.of(year, Month.MAY, 24).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) // Victoria Day
                || date.equals(HolidayRules.weekendToMonday(LocalDate.of(year, Month.JULY, 1))) // fête du Canada
                || date.equals(HolidayRules.nthWeekday(year, Month.AUGUST, 1, DayOfWeek.MONDAY)) // Civic Holiday
                || date.equals(HolidayRules.nthWeekday(year, Month.SEPTEMBER, 1, DayOfWeek.MONDAY)) // fête du Travail
                || date.equals(HolidayRules.nthWeekday(year, Month.OCTOBER, 2, DayOfWeek.MONDAY)) // Action de grâce
                || HolidayRules.isChristmasOrBoxingDayObserved(date);
    }
}
