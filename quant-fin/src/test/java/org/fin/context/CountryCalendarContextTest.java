package org.fin.context;

import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.loading.DataLoader;
import org.fin.loading.LoadingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Chaque instrument suit les fermetures de sa bourse. Les séances servies sont écrites en dur, sans passer par le
 * calendrier testé. Un seul jour à compléter ferait échouer le chargement (seuil à 0 %).
 */
@DisplayName("Contexte avec un calendrier par pays")
class CountryCalendarContextTest {

    // Fermetures réelles de mars à mai 2026.
    private static final Map<Instrument, Set<LocalDate>> CLOSED = Map.of(
            Stock.AAPL, Set.of(LocalDate.parse("2026-04-03"), LocalDate.parse("2026-05-25")),
            Stock.TTE, Set.of(LocalDate.parse("2026-04-03"), LocalDate.parse("2026-04-06"), LocalDate.parse("2026-05-01")));

    @Test
    @DisplayName("Un contexte américain finissant le Vendredi saint s'arrête au jeudi, sans date à compléter")
    void shouldEndOnThursdayBeforeGoodFriday() throws DataContextException {
        FullDataContext context = context("2026-03-02T12:00:00", "2026-04-03T23:00:00", TimeFrame.D, Stock.AAPL);

        assertEquals(LocalDate.parse("2026-04-02"), dates(context, Stock.AAPL, TimeFrame.D).getLast());
    }

    @Test
    @DisplayName("Le 1er mai est un jour de bourse aux États-Unis, pas en France")
    void shouldTradeOnMayFirstInUsOnly() throws DataContextException {
        LocalDate mayFirst = LocalDate.parse("2026-05-01");
        FullDataContext us = context("2026-04-20T12:00:00", "2026-05-16T00:00:00", TimeFrame.D, Stock.AAPL);
        FullDataContext fr = context("2026-04-20T12:00:00", "2026-05-16T00:00:00", TimeFrame.D, Stock.TTE);

        assertEquals(1, dates(us, Stock.AAPL, TimeFrame.D).stream().filter(mayFirst::equals).count());
        assertEquals(0, dates(fr, Stock.TTE, TimeFrame.D).stream().filter(mayFirst::equals).count());
    }

    // Du 30/03 au 29/05 : 45 jours de semaine, moins le 03/04 (US et FR), le 06/04 et le 01/05 (FR) et le 25/05 (US).
    @Test
    @DisplayName("Un contexte France et États-Unis garde les jours où les deux bourses sont ouvertes")
    void shouldKeepDaysOpenInBothCountries() throws DataContextException {
        FullDataContext context = context("2026-03-29T12:00:00", "2026-05-30T00:00:00", TimeFrame.D, Stock.AAPL, Stock.TTE);

        assertEquals(41, dates(context, Stock.AAPL, TimeFrame.D).size());
        assertEquals(dates(context, Stock.TTE, TimeFrame.D), dates(context, Stock.AAPL, TimeFrame.D));
    }

    // Vendredis fériés : le 03/04 dans les deux pays, le 01/05 en France seulement : la semaine reste datée du vendredi partout.
    @Test
    @DisplayName("Un vendredi férié dans un seul pays ne supprime aucune semaine commune")
    void shouldKeepEveryWeek() throws DataContextException {
        FullDataContext context = context("2026-03-23T12:00:00", "2026-05-11T00:00:00", TimeFrame.WK, Stock.AAPL, Stock.TTE);

        assertEquals(List.of("2026-03-27", "2026-04-03", "2026-04-10", "2026-04-17", "2026-04-24", "2026-05-01", "2026-05-08"),
                dates(context, Stock.AAPL, TimeFrame.WK).stream().map(LocalDate::toString).toList());
    }

    private static FullDataContext context(String start, String end, TimeFrame timeFrame, Instrument... instruments) throws DataContextException {
        return new FullDataContext(utc(start), utc(end), new StubImputationStrategy(), List.of(new SessionsLoader()),
                List.of(instruments), List.of(timeFrame), CommonGridMode.INTERSECTION, 0.0);
    }

    private static List<LocalDate> dates(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size())
                .mapToObj(i -> TimeTools.fromLongToZonedDateTime(serie.getTimestamp(i), ZoneIdEnum.UTC.getZoneId()).toLocalDate())
                .toList();
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }

    /**
     * Une bougie par séance réelle en D, une par vendredi en WK, datées à minuit heure locale. Comme les vrais loaders,
     * refuse une fin demandée un jour sans bougie.
     */
    private static final class SessionsLoader implements DataLoader {
        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) throws LoadingException {
            LocalDate first = TimeTools.fromLongToZonedDateTime(start, instrument.getZoneIdEnum().getZoneId()).toLocalDate();
            LocalDate last = TimeTools.fromLongToZonedDateTime(end, instrument.getZoneIdEnum().getZoneId()).toLocalDate();
            List<Candle> candles = first.datesUntil(last.plusDays(1))
                    .filter(day -> timeFrame == TimeFrame.WK
                            ? day.getDayOfWeek() == DayOfWeek.FRIDAY
                            : day.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) < 0 && !CLOSED.get(instrument).contains(day))
                    .map(day -> TimeTools.fromDayStringToLong(day.toString(), instrument.getZoneIdEnum()))
                    .map(date -> Candle.ofAny(instrument, date, 1.0, 1.0, 1.0, 1.0, 0.0))
                    .toList();
            if (candles.getLast().timestamp() != end) {
                throw new LoadingException("no candle on " + last);
            }
            return candles;
        }

        @Override
        public String getLabel() {
            return "sessions";
        }

        @Override
        public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> candles) {
        }
    }
}
