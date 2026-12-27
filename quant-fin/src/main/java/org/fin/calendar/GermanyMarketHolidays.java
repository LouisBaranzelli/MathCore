package org.fin.calendar;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;

/**
 * Jours de fermeture complète de la Bourse de Francfort (Xetra) : ceux de {@link EuropeanMarketHolidays}, plus les 24 et 31
 * décembre. Le lundi de Pentecôte et le 3 octobre étaient aussi fermés jusqu'en 2021.
 * <p>
 * Vérifié de 2015 à 2027. La séance écourtée du 30 décembre (clôture à 14 h) est un jour de bourse normal ici.
 */
public final class GermanyMarketHolidays {

    private static final int LAST_NATIONAL_HOLIDAYS_YEAR = 2021;
    private static final LocalDate REFORMATION_DAY = LocalDate.of(2017, Month.OCTOBER, 31); // 500 ans, une seule fois

    private GermanyMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de Francfort. */
    public static boolean isHoliday(ZonedDateTime dt) {
        return isHoliday(dt.toLocalDate());
    }

    /** Indique si la bourse est fermée pour un jour férié. Un week-end ordinaire n'est pas un jour férié. */
    public static boolean isHoliday(LocalDate date) {
        return EuropeanMarketHolidays.isHoliday(date)
                || HolidayRules.isChristmasEveOrNewYearsEve(date)
                || date.equals(REFORMATION_DAY)
                || (date.getYear() <= LAST_NATIONAL_HOLIDAYS_YEAR && isNationalHoliday(date));
    }

    private static boolean isNationalHoliday(LocalDate date) {
        return HolidayRules.isWhitMonday(date) || date.equals(LocalDate.of(date.getYear(), Month.OCTOBER, 3));
    }
}
