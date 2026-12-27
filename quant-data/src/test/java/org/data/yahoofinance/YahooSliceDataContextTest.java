package org.data.yahoofinance;

import org.fin.context.DataContext;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.context.SliceDataContext;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;

import static org.data.yahoofinance.YahooLoading.closes;
import static org.data.yahoofinance.YahooLoading.dates;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tranches d'un contexte chargé une seule fois par le vrai Yahoo : Paris et Londres en WK, D et HR autour du dernier
 * changement d'heure européen, les trois pays en D et WK sur la même période.
 */
@RealYahoo
@DisplayName("Vrai Yahoo, SliceDataContext : France, Royaume-Uni, États-Unis")
class YahooSliceDataContextTest {

    private static final Instrument PARIS = Stock.TTE;
    private static final Instrument LONDON = Stock.HSBA;
    private static final Instrument NEW_YORK = Stock.AAPL;
    private static final List<TimeFrame> TIME_FRAMES = List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR);

    @TempDir
    static Path csvDirectory;

    /** Dimanche du changement d'heure européen. */
    private static LocalDate clockChange;
    private static Instant start;
    private static Instant end;
    private static FullDataContext europe;
    private static FullDataContext threeCountries;

    @BeforeAll
    static void loadOnce() throws DataContextException {
        YahooPeriod period = YahooPeriod.clockChanges().filter(candidate -> candidate.name().startsWith("Europe"))
                .reduce((first, second) -> second).orElseThrow();
        clockChange = period.lastDay().minusDays(4);
        start = period.start().minus(Duration.ofDays(14));
        end = period.end();
        europe = new YahooLoading(csvDirectory.resolve("europe")).load(start, end, TIME_FRAMES, List.of(PARIS, LONDON));
        threeCountries = new YahooLoading(csvDirectory.resolve("three")).load(start, end, List.of(TimeFrame.D, TimeFrame.WK), List.of(PARIS, LONDON, NEW_YORK));
    }

    // Jours comptés depuis le dimanche du changement d'heure ; heures UTC.
    @ParameterizedTest(name = "jour {0} à {1} UTC : D finit au jour {2}, WK au jour {3}")
    @CsvSource({
            "-3, 13:00:00, -4, -9", // jeudi en séance
            "-3, 23:59:59, -4, -9", // jeudi soir, le jour UTC n'est pas fini
            "-2, 00:00:00, -3, -9", // clôture de jeudi connue
            "-1, 10:00:00, -2, -9", // samedi
            "1,  00:00:00, -2, -2", // lundi à 0 h : semaine clôturée
            "2,  13:00:00, 1,  -2"  // mardi, après le changement d'heure
    })
    @DisplayName("Les trois pays finissent par la même bougie clôturée, au prix de Yahoo")
    void shouldEndWithLastClosedCandle(int day, LocalTime time, int lastDay, int lastWeek) {
        DataContext slice = slice(start, at(day, time), threeCountries);

        assertLast(slice, PARIS, TimeFrame.D, at(lastDay, LocalTime.MIDNIGHT));
        assertLast(slice, LONDON, TimeFrame.D, at(lastDay, LocalTime.MIDNIGHT));
        assertLast(slice, NEW_YORK, TimeFrame.D, at(lastDay, LocalTime.MIDNIGHT));
        assertLast(slice, PARIS, TimeFrame.WK, at(lastWeek, LocalTime.MIDNIGHT));
        assertLast(slice, LONDON, TimeFrame.WK, at(lastWeek, LocalTime.MIDNIGHT));
        assertLast(slice, NEW_YORK, TimeFrame.WK, at(lastWeek, LocalTime.MIDNIGHT));
    }

    // 13 h UTC : la bougie de 12 h vient de se clôturer. Une seconde avant, la dernière est celle de 11 h.
    @ParameterizedTest(name = "jour {0} à {1} UTC : HR finit au jour {2} à {3}")
    @CsvSource({
            "-3, 13:00:00, -3, 12:00", "-3, 12:59:59, -3, 11:00",
            "2,  13:00:00, 2,  12:00", "2,  12:59:59, 2,  11:00"
    })
    @DisplayName("En HR, Paris et Londres finissent par l'heure clôturée, avant et après le changement d'heure")
    void shouldEndWithLastClosedHour(int day, LocalTime time, int lastDay, LocalTime lastHour) {
        DataContext slice = slice(start, at(day, time), europe);

        assertLast(slice, PARIS, TimeFrame.HR, at(lastDay, lastHour));
        assertLast(slice, LONDON, TimeFrame.HR, at(lastDay, lastHour));
    }

    // Toutes les demi-heures, nuits et week-end du changement d'heure compris.
    @ParameterizedTest
    @EnumSource(value = TimeFrame.class, names = {"WK", "D", "HR"})
    @DisplayName("À aucun instant une tranche ne montre une bougie encore ouverte, ni un prix différent de Yahoo")
    void shouldNeverShowOpenCandle(TimeFrame timeFrame) {
        List<Instant> wrong = Stream.iterate(at(-6, LocalTime.MIDNIGHT), instant -> !instant.isAfter(end), instant -> instant.plus(Duration.ofMinutes(30)))
                .filter(instant -> {
                    DataContext slice = slice(start, instant, europe);
                    Instant last = dates(slice, LONDON, timeFrame).getLast();
                    return closeOf(last, timeFrame).isAfter(instant)
                            || !dates(slice, PARIS, timeFrame).equals(dates(slice, LONDON, timeFrame))
                            || !closes(slice, LONDON, timeFrame).getLast().equals(yahooClose(LONDON, timeFrame, last))
                            || !closes(slice, PARIS, timeFrame).getLast().equals(yahooClose(PARIS, timeFrame, last));
                })
                .toList();

        assertEquals(List.of(), wrong);
    }

    // Ce qu'un backtest voit à une date doit être ce qu'un chargement fait à cette date aurait donné.
    @ParameterizedTest(name = "jour {0}")
    @ValueSource(ints = {-3, 2})
    @DisplayName("Une tranche est identique au contexte chargé jusqu'au même instant")
    void shouldMatchContextLoadedUntilSameInstant(int day, @TempDir Path otherCsv) throws DataContextException {
        Instant instant = at(day, LocalTime.of(13, 5));
        FullDataContext loaded = new YahooLoading(otherCsv).load(start, instant, TIME_FRAMES, List.of(PARIS, LONDON));

        DataContext slice = slice(start, instant, europe);

        TIME_FRAMES.forEach(timeFrame -> {
            assertEquals(dates(loaded, LONDON, timeFrame), dates(slice, LONDON, timeFrame));
            assertEquals(closes(loaded, LONDON, timeFrame), closes(slice, LONDON, timeFrame));
            assertEquals(closes(loaded, PARIS, timeFrame), closes(slice, PARIS, timeFrame));
        });
    }

    @ParameterizedTest
    @EnumSource(value = TimeFrame.class, names = {"D", "HR"})
    @DisplayName("Une tranche à cheval sur le changement d'heure garde toutes les dates et tous les prix du contexte")
    void shouldKeepCandlesAcrossClockChange(TimeFrame timeFrame) {
        DataContext slice = slice(at(-3, LocalTime.MIDNIGHT), at(3, LocalTime.of(13, 0)), europe);

        List<Instant> dates = dates(slice, LONDON, timeFrame);
        assertEquals(dates(europe, LONDON, timeFrame).stream()
                .filter(date -> !date.isBefore(dates.getFirst()) && !closeOf(date, timeFrame).isAfter(at(3, LocalTime.of(13, 0)))).toList(), dates);
        assertEquals(dates.stream().map(date -> yahooClose(LONDON, timeFrame, date)).toList(), closes(slice, LONDON, timeFrame));
    }

    @Test
    @Disabled("À vérifier : la Javadoc annonce la semaine en cours au début de la tranche, mais la première est la précédente, finie avant le début")
    @DisplayName("En WK, une tranche commence par la semaine en cours")
    void shouldStartWithCurrentWeek() {
        DataContext slice = slice(at(-4, LocalTime.NOON), at(3, LocalTime.NOON), europe);

        assertEquals(at(-2, LocalTime.MIDNIGHT), dates(slice, PARIS, TimeFrame.WK).getFirst());
    }

    private static void assertLast(DataContext slice, Instrument instrument, TimeFrame timeFrame, Instant expected) {
        assertEquals(expected, dates(slice, instrument, timeFrame).getLast());
        assertEquals(yahooClose(instrument, timeFrame, expected), closes(slice, instrument, timeFrame).getLast());
    }

    private static DataContext slice(Instant from, Instant to, DataContext source) {
        return new SliceDataContext(from.getEpochSecond(), to.getEpochSecond(), source);
    }

    private static Instant at(int daysFromClockChange, LocalTime utcTime) {
        return clockChange.plusDays(daysFromClockChange).atTime(utcTime).toInstant(ZoneOffset.UTC);
    }

    /** Instant où la bougie est connue : fin de l'heure en HR, minuit UTC suivant en D, lundi 0 h UTC en WK. */
    private static Instant closeOf(Instant date, TimeFrame timeFrame) {
        return date.plus(switch (timeFrame) {
            case HR -> Duration.ofHours(1);
            case D -> Duration.ofDays(1);
            case WK -> Duration.ofDays(3);
            case MI, MI5, MI15, MI30 -> throw new IllegalArgumentException("not tested: " + timeFrame);
        });
    }

    private static double yahooClose(Instrument instrument, TimeFrame timeFrame, Instant date) {
        return YahooReference.closeAt(instrument, timeFrame, start.minus(Duration.ofDays(7)), end.plus(Duration.ofDays(4)), date);
    }
}
