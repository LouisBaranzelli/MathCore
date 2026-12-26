package org.fin.context;

import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.instruments.Indicator;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.loading.DataLoader;
import org.fin.loading.VectorDataLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Paris, New York et Tokyo dans un même contexte : en D et WK, les séries doivent porter les mêmes dates au
 * chargement, après une tranche et des deux côtés d'une coupure.
 */
@DisplayName("Contexte multi-fuseaux : dates journalières et hebdomadaires communes")
class MultiZoneDataContextTest {

    private static final Instrument PARIS = Stock.TTE;
    private static final Instrument NEW_YORK = Indicator.VIX;
    private static final Instrument TOKYO = new TokyoInstrument();

    private FullDataContext context;

    private record TokyoInstrument() implements Instrument {
        @Override
        public String getTicker() {
            return "TOKYO";
        }

        @Override
        public String getLabel() {
            return "Tokyo";
        }

        @Override
        public ZoneIdEnum getZoneIdEnum() {
            return ZoneIdEnum.ASIA_TOKYO;
        }
    }

    /** Une bougie par date valide de l'instrument, datée en heure locale comme le font les vrais loaders. */
    private static final class LocalDatesLoader implements DataLoader {
        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) {
            return VectorDataLoader.validDates(instrument, timeFrame, start, end).stream()
                    .map(date -> Candle.ofAny(instrument, date, 1.0, 1.0, 1.0, 1.0, 0.0))
                    .toList();
        }

        @Override
        public String getLabel() {
            return "local dates";
        }

        @Override
        public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> candles) {
        }
    }

    // Du vendredi 06/01/2023 au vendredi 24/02/2023. Fin le lundi 27 à 0 h UTC, quand la semaine du 24 se clôture : il est
    // encore dimanche à New York, déjà lundi à Paris et à Tokyo.
    @BeforeEach
    void setUp() throws DataContextException {
        context = contextBetween(utc("2023-01-06T12:00:00"), utc("2023-02-27T00:00:00"));
    }

    @ParameterizedTest
    @EnumSource(value = TimeFrame.class, names = {"D", "WK"})
    @DisplayName("Le chargement donne les mêmes dates à tous les instruments")
    void shouldLoadSameDates(TimeFrame timeFrame) {
        assertSameDates(context, timeFrame);
        assertEquals(utc("2023-02-24T00:00:00"), last(context.getCandleTimeSerie(NEW_YORK, timeFrame)));
    }

    @ParameterizedTest
    @EnumSource(value = TimeFrame.class, names = {"D", "WK"})
    @DisplayName("Une tranche garde les mêmes dates pour tous les instruments")
    void shouldSliceSameDates(TimeFrame timeFrame) {
        DataContext slice = new SliceDataContext(utc("2023-01-20T12:00:00"), utc("2023-02-17T12:00:00"), context);

        assertSameDates(slice, timeFrame);
        assertEquals(utc("2023-01-20T00:00:00"), slice.getCandleTimeSerie(NEW_YORK, timeFrame).getTimestamp(0));
    }

    // Vendredi 17/02 à midi : ni la bougie du jour ni celle de la semaine ne sont clôturées.
    @ParameterizedTest(name = "{0} : dernière bougie {1}")
    @CsvSource({"D, 2023-02-16T00:00:00", "WK, 2023-02-10T00:00:00"})
    @DisplayName("Une tranche s'arrête à la dernière bougie clôturée, la même pour tous les instruments")
    void shouldEndSliceWithLastClosedCandle(TimeFrame timeFrame, String expected) {
        DataContext slice = new SliceDataContext(utc("2023-01-20T12:00:00"), utc("2023-02-17T12:00:00"), context);

        assertEquals(utc(expected), last(slice.getCandleTimeSerie(PARIS, timeFrame)));
        assertEquals(utc(expected), last(slice.getCandleTimeSerie(NEW_YORK, timeFrame)));
        assertEquals(utc(expected), last(slice.getCandleTimeSerie(TOKYO, timeFrame)));
    }

    // 23 h 30 UTC : il est déjà le lendemain à Paris et à Tokyo, pas à New York. La coupure doit rester la même.
    @ParameterizedTest
    @EnumSource(value = TimeFrame.class, names = {"D", "WK"})
    @DisplayName("Une coupure sépare tous les instruments à la même bougie")
    void shouldSplitAtSameCandle(TimeFrame timeFrame) {
        TemporalSplit split = DataContextSplitter.split(context, utc("2023-02-08T23:30:00"));

        assertSameDates(split.estimation(), timeFrame);
        assertSameDates(split.test(), timeFrame);
    }

    @Test
    @DisplayName("Une tranche commencée en cours de journée garde sa première bougie après une coupure")
    void shouldKeepFirstCandleOfSliceAfterSplit() {
        DataContext slice = new SliceDataContext(utc("2023-01-20T12:00:00"), utc("2023-02-17T12:00:00"), context);

        DataContext estimation = DataContextSplitter.split(slice, utc("2023-02-08T12:00:00")).estimation();

        assertEquals(utc("2023-01-20T00:00:00"), estimation.getCandleTimeSerie(PARIS, TimeFrame.D).getTimestamp(0));
    }

    // À minuit à Paris, il est encore la veille à New York : la bougie du 24 n'est pas commune, elle est écartée. Il est 23 h
    // UTC le 23 : la bougie du 23 n'est pas encore clôturée, la dernière visible est celle du 22.
    @Test
    @DisplayName("Des bornes qui tombent un jour différent selon le fuseau sont ramenées aux dates communes")
    void shouldKeepCommonDatesWhenBoundsFallOnDifferentLocalDays() throws DataContextException {
        long start = TimeTools.fromDayStringToLong("2023-02-06", ZoneIdEnum.EUROPE_PARIS);
        long end = TimeTools.fromDayStringToLong("2023-02-24", ZoneIdEnum.EUROPE_PARIS);

        FullDataContext bounded = contextBetween(start, end);

        assertSameDates(bounded, TimeFrame.D);
        assertEquals(utc("2023-02-22T00:00:00"), last(bounded.getCandleTimeSerie(PARIS, TimeFrame.D)));
    }

    private static FullDataContext contextBetween(long start, long end) throws DataContextException {
        return new FullDataContext(start, end, new StubImputationStrategy(), List.of(new LocalDatesLoader()),
                List.of(PARIS, NEW_YORK, TOKYO), List.of(TimeFrame.D, TimeFrame.WK));
    }

    private static void assertSameDates(DataContext context, TimeFrame timeFrame) {
        long[] expected = dates(context.getCandleTimeSerie(PARIS, timeFrame));
        assertArrayEquals(expected, dates(context.getCandleTimeSerie(NEW_YORK, timeFrame)));
        assertArrayEquals(expected, dates(context.getCandleTimeSerie(TOKYO, timeFrame)));
    }

    private static long[] dates(CandleTimeSerie serie) {
        return IntStream.range(0, serie.size()).mapToLong(serie::getTimestamp).toArray();
    }

    private static long last(CandleTimeSerie serie) {
        return serie.getTimestamp(serie.size() - 1);
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }
}
