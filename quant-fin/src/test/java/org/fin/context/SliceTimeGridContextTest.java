package org.fin.context;

import org.fin.candles.CandleTimeSerie;
import org.fin.candles.CompositeCandleTimeSerie;
import org.fin.instruments.Instrument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.InvalidTimeSerieException;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.ImmutableDoubleTimeSerie;
import org.series.timeserie.TimeFrame;

import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Tranches découpées dans la grille du contexte, sans relire le calendrier des instruments.
 * <p>
 * Le calendrier est aujourd'hui le même pour tous les pays : un jour férié dans un seul pays est simulé par une grille en
 * union qui contient le lundi 1er mai 2023, férié dans le calendrier du projet, comme si une autre place cotait ce jour-là.
 */
@DisplayName("SliceDataContext : début et fin lus dans la grille commune")
class SliceTimeGridContextTest {

    private static final Instrument PARIS = new TestInstrument("PARIS", ZoneIdEnum.EUROPE_PARIS);
    private static final Instrument LONDON = new TestInstrument("LONDON", ZoneIdEnum.EUROPE_LONDON);

    private DataContext source;

    private record TestInstrument(String getTicker, ZoneIdEnum getZoneIdEnum) implements Instrument {
        @Override
        public String getLabel() {
            return getTicker;
        }
    }

    /** Contexte journalier dont toutes les séries portent {@code grid} ; chaque valeur est la position de la bougie. */
    private record GridContext(TimeGrid grid) implements DataContext {
        @Override
        public CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame) {
            try {
                DoubleTimeSerie values = new ImmutableDoubleTimeSerie(grid, IntStream.range(0, grid.size()).asDoubleStream().toArray());
                return new CompositeCandleTimeSerie(instrument, timeFrame, values, values, values, values, values);
            } catch (InvalidTimeSerieException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public CandleTimeGrid getTimeGrid(TimeFrame timeFrame) {
            return new CandleTimeGrid(grid, timeFrame);
        }

        @Override
        public long getCurrentTimestamp() {
            return getEnd();
        }

        @Override
        public Set<Instrument> getInstruments() {
            return Set.of(PARIS, LONDON);
        }

        @Override
        public double getPercentLoaded() {
            return 100.0;
        }

        @Override
        public TimeFrame[] getTimeFrames() {
            return new TimeFrame[]{TimeFrame.D};
        }

        @Override
        public long getStart() {
            return grid.getTimeStamp(0);
        }

        @Override
        public long getEnd() {
            return grid.getTimeStamp(grid.size() - 1);
        }
    }

    // Jeudi 27/04, vendredi 28/04, lundi 01/05 (férié), mardi 02/05, mercredi 03/05, jeudi 04/05.
    @BeforeEach
    void setUp() {
        source = new GridContext(new IrregularTimeGrid(Stream.of("2023-04-27", "2023-04-28", "2023-05-01", "2023-05-02", "2023-05-03", "2023-05-04")
                .mapToLong(day -> utc(day + "T00:00:00"))
                .toArray()));
    }

    @Test
    @DisplayName("Un début sur un jour férié d'un seul pays donne la même première bougie à tous")
    void shouldStartOnHolidayPresentInGrid() {
        DataContext slice = new SliceDataContext(utc("2023-05-01T12:00:00"), utc("2023-05-03T12:00:00"), source);

        long[] expected = {utc("2023-05-01T00:00:00"), utc("2023-05-02T00:00:00")};
        assertArrayEquals(expected, dates(slice, PARIS));
        assertArrayEquals(expected, dates(slice, LONDON));
    }

    // Lundi 22 h 30 UTC, en été : il est mardi 0 h 30 à Paris, encore lundi 23 h 30 à Londres.
    @Test
    @DisplayName("Un début qui tombe un jour différent selon le fuseau retient le jour le plus tardif pour tous")
    void shouldStartOnLatestLocalDay() {
        DataContext slice = new SliceDataContext(utc("2023-05-01T22:30:00"), utc("2023-05-04T00:00:00"), source);

        long[] expected = {utc("2023-05-02T00:00:00"), utc("2023-05-03T00:00:00")};
        assertArrayEquals(expected, dates(slice, PARIS));
        assertArrayEquals(expected, dates(slice, LONDON));
    }

    @Test
    @DisplayName("La grille d'une tranche porte les dates de ses séries et n'est calculée qu'une fois")
    void shouldExposeGridOnce() {
        DataContext slice = new SliceDataContext(utc("2023-04-28T12:00:00"), utc("2023-05-03T12:00:00"), source);

        CandleTimeGrid grid = slice.getTimeGrid(TimeFrame.D);
        assertEquals(3, slice.getSize(TimeFrame.D));
        assertArrayEquals(dates(slice, PARIS), IntStream.range(0, grid.grid().size()).mapToLong(grid.grid()::getTimeStamp).toArray());
        assertSame(grid, slice.getTimeGrid(TimeFrame.D));
    }

    // Les valeurs suivent les dates : la tranche de tranche commence à la position 2 du contexte d'origine.
    @Test
    @DisplayName("Une tranche de tranche, puis une coupure, gardent les bonnes bougies")
    void shouldNestViews() {
        DataContext slice = new SliceDataContext(utc("2023-04-28T12:00:00"), utc("2023-05-04T00:00:00"), source);
        DataContext nested = new SliceDataContext(utc("2023-05-01T12:00:00"), utc("2023-05-04T00:00:00"), slice);

        TemporalSplit split = DataContextSplitter.split(nested, utc("2023-05-02T12:00:00"));

        assertEquals(2.0, nested.getCandleTimeSerie(LONDON, TimeFrame.D).getCandle(0).close());
        assertArrayEquals(new long[]{utc("2023-05-01T00:00:00")}, dates(split.estimation(), PARIS));
        assertArrayEquals(new long[]{utc("2023-05-03T00:00:00")}, dates(split.test(), PARIS));
    }

    private static long[] dates(DataContext context, Instrument instrument) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, TimeFrame.D);
        return IntStream.range(0, serie.size()).mapToLong(serie::getTimestamp).toArray();
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }
}
