package org.fin.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;
import java.util.Set;

/**
 * Jours de fermeture complète des bourses américaines (NYSE et Nasdaq), à ne pas confondre avec les jours fériés
 * fédéraux : la bourse ferme le Vendredi saint, mais ouvre à Columbus Day et Veterans Day.
 * <p>
 * Les dates suivent la règle 7.2 du NYSE : un férié tombant un samedi est avancé au vendredi, un dimanche reporté au
 * lundi. Les fermetures exceptionnelles, imprévisibles, sont à ajouter à la main dans {@link #SPECIAL_CLOSURES}.
 * <p>
 * Vérifié avec les calendriers officiels de 2020 à 2029. Les fermetures exceptionnelles antérieures à 2020 manquent. Les
 * séances écourtées (clôture à 13 h) sont des jours de bourse normaux ici.
 */
public final class UsMarketHolidays {

    private static final int FIRST_JUNETEENTH_YEAR = 2022;

    private static final Set<LocalDate> SPECIAL_CLOSURES = Set.of(
            LocalDate.of(2025, Month.JANUARY, 9) // deuil national, Jimmy Carter
    );

    private UsMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de New York. */
    public static boolean isHoliday(ZonedDateTime dt) {
        return isHoliday(dt.toLocalDate());
    }

    /** Indique si la bourse est fermée pour un jour férié. Un week-end ordinaire n'est pas un jour férié. */
    public static boolean isHoliday(LocalDate date) {
        int year = date.getYear();
        return SPECIAL_CLOSURES.contains(date)
                || date.equals(newYear(year))
                || date.equals(HolidayRules.nthWeekday(year, Month.JANUARY, 3, DayOfWeek.MONDAY)) // Martin Luther King
                || date.equals(HolidayRules.nthWeekday(year, Month.FEBRUARY, 3, DayOfWeek.MONDAY)) // Washington
                || HolidayRules.isGoodFriday(date) // Vendredi saint
                || date.equals(HolidayRules.lastWeekday(year, Month.MAY, DayOfWeek.MONDAY)) // Memorial Day
                || (year >= FIRST_JUNETEENTH_YEAR && date.equals(observed(LocalDate.of(year, Month.JUNE, 19)))) // Juneteenth
                || date.equals(observed(LocalDate.of(year, Month.JULY, 4)))
                || date.equals(HolidayRules.nthWeekday(year, Month.SEPTEMBER, 1, DayOfWeek.MONDAY)) // Labor Day
                || date.equals(HolidayRules.nthWeekday(year, Month.NOVEMBER, 4, DayOfWeek.THURSDAY)) // Thanksgiving
                || date.equals(observed(LocalDate.of(year, Month.DECEMBER, 25)));
    }

    /** Un 1er janvier samedi n'est pas avancé : la bourse reste ouverte le 31 décembre, jour de clôture comptable. */
    private static LocalDate newYear(int year) {
        LocalDate newYear = LocalDate.of(year, Month.JANUARY, 1);
        return newYear.getDayOfWeek() == DayOfWeek.SATURDAY ? newYear : observed(newYear);
    }

    private static LocalDate observed(LocalDate holiday) {
        return switch (holiday.getDayOfWeek()) {
            case SATURDAY -> holiday.minusDays(1);
            case SUNDAY -> holiday.plusDays(1);
            default -> holiday;
        };
    }
}
