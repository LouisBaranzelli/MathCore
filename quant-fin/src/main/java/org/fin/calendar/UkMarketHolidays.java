package org.fin.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZonedDateTime;
import java.util.Set;

/**
 * Jours de fermeture complète de la Bourse de Londres : les jours fériés (bank holidays) d'Angleterre. Un férié à date
 * fixe tombant un week-end est reporté aux jours ouvrés suivants.
 * <p>
 * Le gouvernement déplace ou ajoute parfois un férié : ces dates, imprévisibles, sont à ajouter à la main dans
 * {@link #SPECIAL_CLOSURES} et {@link #MOVED_HOLIDAYS}. Celles d'avant 2020 manquent. Les séances écourtées (clôture à
 * 12 h 30 avant Noël et le Nouvel An) sont des jours de bourse normaux ici.
 */
public final class UkMarketHolidays {

    private static final Set<LocalDate> SPECIAL_CLOSURES = Set.of(
            LocalDate.of(2020, Month.MAY, 8), // 75 ans de la Victoire, remplace le 4 mai
            LocalDate.of(2022, Month.JUNE, 2), // Spring Bank Holiday, remplace le 30 mai
            LocalDate.of(2022, Month.JUNE, 3), // jubilé de platine d'Élisabeth II
            LocalDate.of(2022, Month.SEPTEMBER, 19), // funérailles d'Élisabeth II
            LocalDate.of(2023, Month.MAY, 8) // couronnement de Charles III
    );

    /** Lundis habituellement fériés, mais ouverts car le férié a été déplacé cette année-là. */
    private static final Set<LocalDate> MOVED_HOLIDAYS = Set.of(
            LocalDate.of(2020, Month.MAY, 4),
            LocalDate.of(2022, Month.MAY, 30)
    );

    private UkMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de Londres. */
    public static boolean isHoliday(ZonedDateTime dt) {
        return isHoliday(dt.toLocalDate());
    }

    /** Indique si la bourse est fermée pour un jour férié. Un week-end ordinaire n'est pas un jour férié. */
    public static boolean isHoliday(LocalDate date) {
        return SPECIAL_CLOSURES.contains(date) || (isRegularHoliday(date) && !MOVED_HOLIDAYS.contains(date));
    }

    private static boolean isRegularHoliday(LocalDate date) {
        int year = date.getYear();
        return date.equals(HolidayRules.weekendToMonday(LocalDate.of(year, Month.JANUARY, 1)))
                || HolidayRules.isGoodFriday(date)
                || HolidayRules.isEasterMonday(date)
                || date.equals(HolidayRules.nthWeekday(year, Month.MAY, 1, DayOfWeek.MONDAY)) // Early May
                || date.equals(HolidayRules.lastWeekday(year, Month.MAY, DayOfWeek.MONDAY)) // Spring
                || date.equals(HolidayRules.lastWeekday(year, Month.AUGUST, DayOfWeek.MONDAY)) // Summer
                || HolidayRules.isChristmasOrBoxingDayObserved(date);
    }
}
