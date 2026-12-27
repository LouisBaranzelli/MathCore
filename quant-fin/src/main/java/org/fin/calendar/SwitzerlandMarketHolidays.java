package org.fin.calendar;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;

/**
 * Jours de fermeture complète de la Bourse de Zurich (SIX) : ceux de {@link EuropeanMarketHolidays}, plus le 2 janvier,
 * l'Ascension, le lundi de Pentecôte, le 1er août, et les 24 et 31 décembre.
 * <p>
 * Vérifié de 2015 à 2027.
 */
public final class SwitzerlandMarketHolidays {

    private SwitzerlandMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de Zurich. */
    public static boolean isHoliday(ZonedDateTime dt) {
        return isHoliday(dt.toLocalDate());
    }

    /** Indique si la bourse est fermée pour un jour férié. Un week-end ordinaire n'est pas un jour férié. */
    public static boolean isHoliday(LocalDate date) {
        int year = date.getYear();
        return EuropeanMarketHolidays.isHoliday(date)
                || date.equals(LocalDate.of(year, Month.JANUARY, 2))
                || HolidayRules.isAscension(date)
                || HolidayRules.isWhitMonday(date)
                || date.equals(LocalDate.of(year, Month.AUGUST, 1))
                || HolidayRules.isChristmasEveOrNewYearsEve(date);
    }
}
