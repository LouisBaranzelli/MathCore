package org.fin.calendar;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;

/**
 * Jours de fermeture complète de la Bourse de Milan : ceux de {@link EuropeanMarketHolidays}, plus le 15 août et, jusqu'en
 * 2026, les 24 et 31 décembre. Ces deux jours deviennent des séances écourtées en 2027, donc des jours de bourse ici.
 * <p>
 * Vérifié de 2015 à 2027.
 */
public final class ItalyMarketHolidays {

    private static final int LAST_CLOSED_EVES_YEAR = 2026;

    private ItalyMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de Milan. */
    public static boolean isHoliday(ZonedDateTime dt) {
        return isHoliday(dt.toLocalDate());
    }

    /** Indique si la bourse est fermée pour un jour férié. Un week-end ordinaire n'est pas un jour férié. */
    public static boolean isHoliday(LocalDate date) {
        return EuropeanMarketHolidays.isHoliday(date)
                || date.equals(LocalDate.of(date.getYear(), Month.AUGUST, 15))
                || (date.getYear() <= LAST_CLOSED_EVES_YEAR && HolidayRules.isChristmasEveOrNewYearsEve(date));
    }
}
