package org.fin.calendar;

import org.series.TimeTools;
import org.series.timeserie.TimeFrame;

import java.time.ZoneId;
import java.time.ZoneOffset;

/** Dates de bougies comparables entre instruments de fuseaux différents. */
public final class CandleTimestamps {

    private CandleTimestamps() {
    }

    /**
     * Date commune à tous les fuseaux (epoch secondes). Une bougie {@code D} ou {@code WK} désigne un jour civil, pas
     * un instant : sa date locale est placée à minuit UTC. Une bougie intraday désigne un instant et reste inchangée.
     * <p>
     * À n'appliquer qu'une fois, sur la date locale d'origine. Le résultat {@code D} ou {@code WK} se lit ensuite en
     * UTC : relu à New York, minuit UTC tombe la veille.
     *
     * @param zoneId fuseau de l'instrument
     */
    public static long toCommonTimestamp(long timestamp, TimeFrame timeFrame, ZoneId zoneId) {
        return switch (timeFrame) {
            case D, WK -> TimeTools.fromZonedDateTimeToLong(
                    TimeTools.fromLongToZonedDateTime(timestamp, zoneId).toLocalDate().atStartOfDay(ZoneOffset.UTC));
            case MI, MI5, MI15, MI30, HR -> timestamp;
        };
    }

    /**
     * Inverse de {@link #toCommonTimestamp} : une date commune {@code D} ou {@code WK} redevient minuit, heure de
     * {@code zoneId}.
     */
    public static long toLocalTimestamp(long commonTimestamp, TimeFrame timeFrame, ZoneId zoneId) {
        return switch (timeFrame) {
            case D, WK -> TimeTools.fromZonedDateTimeToLong(
                    TimeTools.fromLongToZonedDateTime(commonTimestamp, ZoneOffset.UTC).toLocalDate().atStartOfDay(zoneId));
            case MI, MI5, MI15, MI30, HR -> commonTimestamp;
        };
    }

    /** Fuseau dans lequel lire une date commune : UTC en {@code D} et {@code WK}, celui de l'instrument en intraday. */
    public static ZoneId readingZone(TimeFrame timeFrame, ZoneId instrumentZone) {
        return switch (timeFrame) {
            case D, WK -> ZoneOffset.UTC;
            case MI, MI5, MI15, MI30, HR -> instrumentZone;
        };
    }
}
