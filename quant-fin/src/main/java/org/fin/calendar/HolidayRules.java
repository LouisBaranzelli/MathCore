package org.fin.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.TemporalAdjusters;

/** Règles de calcul des jours fériés communes à plusieurs bourses. */
final class HolidayRules {

    private HolidayRules() {
    }

    static boolean isGoodFriday(LocalDate date) {
        return date.equals(easterSunday(date.getYear()).minusDays(2));
    }

    static boolean isEasterMonday(LocalDate date) {
        return date.equals(easterSunday(date.getYear()).plusDays(1));
    }

    static boolean isAscension(LocalDate date) {
        return date.equals(easterSunday(date.getYear()).plusDays(39));
    }

    static boolean isWhitMonday(LocalDate date) {
        return date.equals(easterSunday(date.getYear()).plusDays(50));
    }

    static boolean isChristmasEveOrNewYearsEve(LocalDate date) {
        return date.getMonth() == Month.DECEMBER && (date.getDayOfMonth() == 24 || date.getDayOfMonth() == 31);
    }

    /**
     * Noël et le 26 décembre, reportés aux jours ouvrés suivants s'ils tombent un week-end (Royaume-Uni, Canada). Le 27 et
     * le 28 ne sont chômés que s'ils tombent un lundi ou un mardi, donc juste après un week-end qui contient un des deux fériés.
     */
    static boolean isChristmasOrBoxingDayObserved(LocalDate date) {
        if (date.getMonth() != Month.DECEMBER) {
            return false;
        }
        return switch (date.getDayOfMonth()) {
            case 25, 26 -> true;
            case 27, 28 -> date.getDayOfWeek() == DayOfWeek.MONDAY || date.getDayOfWeek() == DayOfWeek.TUESDAY;
            default -> false;
        };
    }

    /** Jour chômé d'un férié reporté au lundi quand il tombe un week-end. */
    static LocalDate weekendToMonday(LocalDate holiday) {
        return switch (holiday.getDayOfWeek()) {
            case SATURDAY -> holiday.plusDays(2);
            case SUNDAY -> holiday.plusDays(1);
            default -> holiday;
        };
    }

    static LocalDate nthWeekday(int year, Month month, int n, DayOfWeek dayOfWeek) {
        return LocalDate.of(year, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(n, dayOfWeek));
    }

    static LocalDate lastWeekday(int year, Month month, DayOfWeek dayOfWeek) {
        return LocalDate.of(year, month, 1).with(TemporalAdjusters.lastInMonth(dayOfWeek));
    }

    /** Dimanche de Pâques grégorien, algorithme de Meeus. */
    static LocalDate easterSunday(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30;
        int l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int n = h + l - 7 * m + 114;
        return LocalDate.of(year, n / 31, n % 31 + 1);
    }
}
