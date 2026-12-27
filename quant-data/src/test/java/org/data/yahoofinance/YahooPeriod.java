package org.data.yahoofinance;

import org.fin.calendar.AlignerService;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.series.ZoneIdEnum;
import org.series.timegrid.TimeFrameAligner;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.time.zone.ZoneOffsetTransition;
import java.util.stream.Stream;

/**
 * Période de test. Yahoo ne garde les heures que 730 jours et les demi-heures que 60 jours : les périodes intraday sont
 * donc calculées à partir d'aujourd'hui.
 */
record YahooPeriod(String name, Instant start, Instant end) {

    private static final ZoneId LONDON = ZoneIdEnum.EUROPE_LONDON.getZoneId();
    private static final Duration HOURLY_HISTORY = Duration.ofDays(700);

    /**
     * Une période par changement d'heure, en Europe puis aux États-Unis, sur l'historique HR : du dimanche une semaine avant
     * au jeudi suivant, 15 h 40 à Londres. Paris, Londres et New York sont en séance à cette heure.
     */
    static Stream<YahooPeriod> clockChanges() {
        return Stream.of(ZoneIdEnum.EUROPE_PARIS, ZoneIdEnum.AMERICA_NEW_YORK).flatMap(zone -> clockChanges(zone.getZoneId()));
    }

    private static Stream<YahooPeriod> clockChanges(ZoneId zone) {
        Instant now = Instant.now();
        Instant oldest = now.minus(HOURLY_HISTORY);
        return Stream.iterate(zone.getRules().nextTransition(oldest.plus(8, ChronoUnit.DAYS)),
                        transition -> transition.getInstant().isBefore(now.minus(6, ChronoUnit.DAYS)),
                        transition -> zone.getRules().nextTransition(transition.getInstant()))
                .map(ZoneOffsetTransition::getInstant)
                .map(instant -> instant.atZone(zone).toLocalDate())
                .map(sunday -> new YahooPeriod(zone.getId() + " " + sunday, noon(sunday.minusDays(7)), inSession(sunday.plusDays(4))));
    }

    /**
     * Du dimanche au jeudi 15 h 40, heure de Londres, dans la dernière semaine sans férié à Paris, Londres ni New York (donc
     * sans séance écourtée), d'au moins 7 jours : assez récente pour MI30.
     */
    static YahooPeriod recentWeek() {
        LocalDate lastSunday = LocalDate.now(LONDON).minusDays(7).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        LocalDate sunday = Stream.iterate(lastSunday, day -> day.minusWeeks(1))
                .limit(6)
                .filter(day -> day.plusDays(1).datesUntil(day.plusDays(6)).allMatch(YahooPeriod::isOpenEverywhere))
                .findFirst().orElseThrow(() -> new IllegalStateException("no recent week without holiday"));
        return new YahooPeriod("semaine du " + sunday.plusDays(1), noon(sunday), inSession(sunday.plusDays(4)));
    }

    LocalDate lastDay() {
        return end.atZone(LONDON).toLocalDate();
    }

    @Override
    public String toString() {
        return name;
    }

    private static boolean isOpenEverywhere(LocalDate day) {
        return Stream.of(Stock.TTE, Stock.HSBA, Stock.AAPL).allMatch(instrument -> isOpen(instrument, day));
    }

    private static boolean isOpen(Instrument instrument, LocalDate day) {
        TimeFrameAligner aligner = AlignerService.get(instrument);
        return aligner.isValidDay(day.atStartOfDay(instrument.getZoneIdEnum().getZoneId()));
    }

    private static Instant noon(LocalDate day) {
        return day.atTime(12, 0).atZone(LONDON).toInstant();
    }

    private static Instant inSession(LocalDate day) {
        return day.atTime(15, 40).atZone(LONDON).toInstant();
    }
}
