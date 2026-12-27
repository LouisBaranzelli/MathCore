package org.fin.calendar;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;

/**
 * Jours de fermeture complète d'Euronext Amsterdam, à ne pas confondre avec les jours fériés néerlandais : la bourse
 * ferme le Vendredi saint et le 1er mai, mais ouvre le jour du Roi, à l'Ascension et le lundi de Pentecôte.
 * <p>
 * Un férié tombant un week-end n'est pas reporté. Vérifié avec les calendriers d'Euronext de 2019 à 2027. Les séances
 * écourtées (24 et 31 décembre) sont des jours de bourse normaux ici.
 */
public final class NetherlandsMarketHolidays {

    private NetherlandsMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure d'Amsterdam. */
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
