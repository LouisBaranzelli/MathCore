package org.fin.calendar;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;

/**
 * Jours de fermeture complète de Paris, Bruxelles et Madrid : 1er janvier, Vendredi saint, lundi de Pâques, 1er mai, 25
 * et 26 décembre. Un férié tombant un week-end n'est pas reporté.
 * <p>
 * Francfort, Milan et Zurich ferment aussi ces jours-là et ajoutent leurs propres fermetures. Les séances écourtées (24 et
 * 31 décembre) sont des jours de bourse normaux ici, même à Madrid en 2021, où la bourse aurait été fermée.
 */
public final class EuropeanMarketHolidays {

    private EuropeanMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de la bourse. */
    public static boolean isHoliday(ZonedDateTime dt) {
        return isHoliday(dt.toLocalDate());
    }

    /** Indique si la bourse est fermée pour un jour férié. Un week-end ordinaire n'est pas un jour férié. */
    public static boolean isHoliday(LocalDate date) {
        int year = date.getYear();
        return date.equals(LocalDate.of(year, Month.JANUARY, 1))
                || HolidayRules.isGoodFriday(date)
                || HolidayRules.isEasterMonday(date)
                || date.equals(LocalDate.of(year, Month.MAY, 1))
                || date.equals(LocalDate.of(year, Month.DECEMBER, 25))
                || date.equals(LocalDate.of(year, Month.DECEMBER, 26));
    }
}
