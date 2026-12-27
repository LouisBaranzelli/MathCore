package org.fin.calendar;

import java.time.LocalDate;
import java.time.ZonedDateTime;

/**
 * Fermetures communes aux bourses de Paris, Bruxelles, Francfort, Milan, Madrid et Zurich : 1er janvier, Vendredi saint,
 * lundi de Pâques, 1er mai et 25 décembre.
 * <p>
 * Les fermetures propres à une partie de ces bourses manquent : le 26 décembre partout, les 24 et 31 décembre à
 * Francfort et Zurich (et à Milan jusqu'en 2026), l'Ascension, le lundi de Pentecôte, le 2 janvier et le 1er août à
 * Zurich, le 15 août à Milan.
 */
public final class EuropeanMarketHolidays {

    private EuropeanMarketHolidays() {
    }

    /** Lit le jour de {@code dt} dans son propre fuseau : le passer à l'heure de la bourse. */
    public static boolean isHoliday(ZonedDateTime dt) {
        LocalDate date = dt.toLocalDate();
        return TradingBusinessDayUtil.isFixedHoliday(dt)
                || HolidayRules.isGoodFriday(date)
                || HolidayRules.isEasterMonday(date);
    }
}
