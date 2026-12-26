package org.fin.context;

import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.instruments.Instrument;
import org.fin.loading.DataContainerFactory;
import org.fin.loading.DataLoader;
import org.fin.loading.VectorDataLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Union des séances, en HR et en hiver. Heures UTC des bougies : Paris et Bruxelles 8 h à 16 h, Londres 9 h à 17 h.
 * Du lundi 20/02/2023 au vendredi 24/02/2023, soit 45 bougies attendues par instrument.
 */
@DisplayName("FullDataContext : union des dates des instruments")
class UnionGridTest {

    private static final Instrument PARIS = new TestInstrument("PARIS", ZoneIdEnum.EUROPE_PARIS);
    private static final Instrument LONDON = new TestInstrument("LONDON", ZoneIdEnum.EUROPE_LONDON);
    private static final Instrument BRUSSELS = new TestInstrument("BRUSSELS", ZoneIdEnum.EUROPE_PARIS);

    private static final long START = utc("2023-02-20T00:00:00");
    private static final long END = utc("2023-02-24T20:00:00");
    private static final long FOUR_DAYS = 4 * 86_400;

    private record TestInstrument(String getTicker, ZoneIdEnum getZoneIdEnum) implements Instrument {
        @Override
        public String getLabel() {
            return getTicker;
        }
    }

    /** Une bougie par date attendue, dont la clôture est la position. */
    private record PositionLoader() implements DataLoader {
        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) {
            List<Long> dates = VectorDataLoader.validDates(instrument, timeFrame, start, end);
            return IntStream.range(0, dates.size())
                    .mapToObj(i -> Candle.ofAny(instrument, dates.get(i), i, i, i, i, 0.0))
                    .toList();
        }

        @Override
        public String getLabel() {
            return "position loader";
        }

        @Override
        public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> candles) {
        }
    }

    // 10 heures par jour (8 h à 17 h UTC), moins le premier lundi 8 h, où Londres n'a encore aucun prix.
    @Test
    @DisplayName("L'union garde les heures de chaque place et commence quand tous les instruments ont un prix")
    void shouldKeepHoursOfEveryMarket() throws DataContextException {
        FullDataContext context = context(0.12, PARIS, LONDON);

        long[] paris = dates(context, PARIS);
        assertEquals(49, paris.length);
        assertEquals(49, context.getSize(TimeFrame.HR));
        assertEquals(utc("2023-02-20T09:00:00"), paris[0]);
        assertEquals(utc("2023-02-20T17:00:00"), paris[8]);
        assertEquals(utc("2023-02-21T08:00:00"), paris[9]);
        assertArrayEquals(paris, dates(context, LONDON));
    }

    // Lundi 17 h UTC : Paris est fermé, sa dernière bougie est celle de 16 h (position 8).
    @Test
    @DisplayName("Une date où l'instrument ne cote pas reprend sa dernière valeur passée")
    void shouldCarryLastValue() throws DataContextException {
        CandleTimeSerie paris = context(0.12, PARIS, LONDON).getCandleTimeSerie(PARIS, TimeFrame.HR);

        assertEquals(8.0, paris.getCandle(7).close());
        assertEquals(8.0, paris.getCandle(8).close());
        assertEquals(9.0, paris.getCandle(9).close());
    }

    // Paris n'a pas de bougie à 17 h UTC : 5 dates sur 49.
    @Test
    @DisplayName("Avec le seuil par défaut, l'union de deux fuseaux différents est refusée en HR")
    void shouldRejectDifferentZonesWithDefaultThreshold() {
        DataContextException error = assertThrows(DataContextException.class,
                () -> context(DataContainerFactory.DEFAULT_MAX_COMPLETED_SHARE, PARIS, LONDON));

        assertEquals("Incomplete data: PARIS HR: 5 of 49 dates missing (10.2 %), maximum is 5.0 %", error.getMessage());
    }

    @Test
    @DisplayName("Avec le seuil par défaut, l'union de deux pays du même fuseau est acceptée")
    void shouldAcceptSameZoneWithDefaultThreshold() throws DataContextException {
        FullDataContext context = context(DataContainerFactory.DEFAULT_MAX_COMPLETED_SHARE, PARIS, BRUSSELS);

        assertEquals(45, context.getSize(TimeFrame.HR));
        assertArrayEquals(dates(context, PARIS), dates(context, BRUSSELS));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN})
    @DisplayName("Un seuil hors de [0, 1] est refusé")
    void shouldRejectInvalidThreshold(double maxCompletedShare) {
        assertThrows(IllegalArgumentException.class, () -> context(maxCompletedShare, PARIS, BRUSSELS));
    }

    // Mardi 8 h UTC : Paris ouvre, Londres est encore fermé.
    @ParameterizedTest
    @EnumSource(CommonGridMode.class)
    @DisplayName("Une tranche commence à la même date pour tous les instruments, même si l'un d'eux est fermé")
    void shouldSliceSameDates(CommonGridMode gridMode) throws DataContextException {
        DataContext slice = new SliceDataContext(utc("2023-02-21T08:00:00"), utc("2023-02-22T12:00:00"),
                context(gridMode, 0.12, PARIS, LONDON));

        assertArrayEquals(dates(slice, PARIS), dates(slice, LONDON));
    }

    private static FullDataContext context(double maxCompletedShare, Instrument... instruments) throws DataContextException {
        return context(CommonGridMode.UNION, maxCompletedShare, instruments);
    }

    private static FullDataContext context(CommonGridMode gridMode, double maxCompletedShare, Instrument... instruments) throws DataContextException {
        return new FullDataContext(START, END, new LastObservationCarriedForwardStrategy(FOUR_DAYS, 0.0),
                List.of(new PositionLoader()), List.of(instruments), List.of(TimeFrame.HR), gridMode, maxCompletedShare);
    }

    private static long[] dates(DataContext context, Instrument instrument) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, TimeFrame.HR);
        return IntStream.range(0, serie.size()).mapToLong(serie::getTimestamp).toArray();
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }
}
