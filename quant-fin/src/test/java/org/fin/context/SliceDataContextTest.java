package org.fin.context;

import org.fin.candles.CandleTimeSerie;
import org.fin.loading.DataLoader;
import org.fin.loading.DummyDataLoader;
import org.fin.context.FullDataContext;
import org.fin.context.SliceDataContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.fin.instruments.Stock;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SliceDataContextTest {

    @Nested
    @DisplayName("Tests de creation et de decoupage de SliceDataContext")
    class SliceDataContextCreationTests {

        @Test
        @DisplayName("Devrait charger correctement le contexte parent et extraire la sous-tranche")
        void shouldCreateFullAndSliceDataContextCorrectly() throws DataContextException {
            // Given 01 Janvier 2020: Mercredi
            DataLoader dataloader = new DummyDataLoader();
            long startFull = TimeTools.fromDayStringToLong("2020-01-01", ZoneIdEnum.EUROPE_PARIS);
            long endFull = TimeTools.fromDayStringToLong("2020-01-30", ZoneIdEnum.EUROPE_PARIS);

            FullDataContext dataContextInDays = new FullDataContext(
                    startFull,
                    endFull,
                    new StubImputationStrategy(),
                    List.of(dataloader),
                    List.of(Stock.TTE, Stock.AI),
                    List.of(TimeFrame.HR, TimeFrame.D, TimeFrame.MI5)
            );

            // Then : Vérification du contexte parent
            int expectedDailyFullSize = 19; // du 2 au 28, hors week-ends : à minuit à Paris (23h UTC), la bougie du 29 est encore ouverte
            int expectedHourlyFullSize = 20 * (8 + 1); // 9h-17h les 2 bornes incluse
            int expected5minlyFullSize = 20 * (8 * 12 + 6); // de 9h à 17h25

            int hourSize = dataContextInDays.getCandleTimeSerie(Stock.TTE, TimeFrame.HR).size();


            assertEquals(expectedDailyFullSize, dataContextInDays.getCandleTimeSerie(Stock.TTE, TimeFrame.D).size());
            assertEquals(expected5minlyFullSize, dataContextInDays.getCandleTimeSerie(Stock.TTE, TimeFrame.MI5).size());
            assertEquals(expectedHourlyFullSize, hourSize);

            // When : Découpage du 10 au 20 janvier
            long startSlice = TimeTools.fromDayStringToLong("2020-01-10", ZoneIdEnum.EUROPE_PARIS);
            long endSlice = TimeTools.fromDayStringToLong("2020-01-20", ZoneIdEnum.EUROPE_PARIS);

            SliceDataContext sliceDataContext = new SliceDataContext(startSlice, endSlice, dataContextInDays);

            // Then : Vérification de la tranche
            int expectedDailySliceSize = 6; // du 10 au 17 : la bougie du 20 vient de s'ouvrir à la fin de la tranche
            int expectedHourlySliceSize = 6 * (8 + 1) + 1; // + 1 car débute à minuit donc integre 17h de la journée précédente

            assertEquals(expectedDailySliceSize, sliceDataContext.getCandleTimeSerie(Stock.TTE, TimeFrame.D).size());
            assertEquals(expectedHourlySliceSize, sliceDataContext.getCandleTimeSerie(Stock.TTE, TimeFrame.HR).size());

            startSlice = TimeTools.fromDateTimeStringToLong("2020-01-10T10:06:00", ZoneIdEnum.EUROPE_PARIS); // -> Mercredi = 10 Janvier 2020
            endSlice = TimeTools.fromDateTimeStringToLong("2020-01-20T16:00:00", ZoneIdEnum.EUROPE_PARIS);

            sliceDataContext = new SliceDataContext(startSlice, endSlice, dataContextInDays);

            // Then : Vérification de la tranche
            expectedDailySliceSize = 6;
            expectedHourlySliceSize = 7 * (8 + 1) - 3; // sans 9h le 10, ni 16h et 17h le 20 : à 16h, la dernière clôturée est celle de 15h

            assertEquals(expectedDailySliceSize, sliceDataContext.getCandleTimeSerie(Stock.TTE, TimeFrame.D).size());
            assertEquals(expectedHourlySliceSize, sliceDataContext.getCandleTimeSerie(Stock.TTE, TimeFrame.HR).size());

            long targetStart =  TimeTools.fromDateTimeStringToLong("2020-01-10T10:00:00", ZoneIdEnum.EUROPE_PARIS);
            assertEquals(targetStart,  sliceDataContext.getCandleTimeSerie(Stock.TTE, TimeFrame.HR).getFirst().timestamp());
        }

        // Vendredi 17/01/2020 à 14h : le mélange D et HR ne doit montrer que ce qui est clôturé à cet instant.
        @Test
        @DisplayName("À 14h, montre la bougie de 13h et la journée de la veille, pas la journée en cours")
        void shouldNotExposeOpenCandlesAcrossTimeFrames() throws DataContextException {
            FullDataContext full = new FullDataContext(
                    TimeTools.fromDayStringToLong("2020-01-01", ZoneIdEnum.EUROPE_PARIS),
                    TimeTools.fromDayStringToLong("2020-01-30", ZoneIdEnum.EUROPE_PARIS),
                    new StubImputationStrategy(), List.of(new DummyDataLoader()), List.of(Stock.TTE), List.of(TimeFrame.HR, TimeFrame.D));
            long now = TimeTools.fromDateTimeStringToLong("2020-01-17T14:00:00", ZoneIdEnum.EUROPE_PARIS);

            SliceDataContext slice = new SliceDataContext(TimeTools.fromDayStringToLong("2020-01-10", ZoneIdEnum.EUROPE_PARIS), now, full);

            CandleTimeSerie hourly = slice.getCandleTimeSerie(Stock.TTE, TimeFrame.HR);
            CandleTimeSerie daily = slice.getCandleTimeSerie(Stock.TTE, TimeFrame.D);
            assertEquals(TimeTools.fromDateTimeStringToLong("2020-01-17T13:00:00", ZoneIdEnum.EUROPE_PARIS), hourly.getTimestamp(hourly.size() - 1));
            assertEquals(TimeTools.fromDayStringToLong("2020-01-16", ZoneIdEnum.UTC), daily.getTimestamp(daily.size() - 1));
        }

        @Test
        @DisplayName("Rejette une tranche trop courte pour contenir une bougie clôturée")
        void shouldRejectSliceWithoutClosedCandle() throws DataContextException {
            FullDataContext full = new FullDataContext(
                    TimeTools.fromDayStringToLong("2020-01-01", ZoneIdEnum.EUROPE_PARIS),
                    TimeTools.fromDayStringToLong("2020-01-30", ZoneIdEnum.EUROPE_PARIS),
                    new StubImputationStrategy(), List.of(new DummyDataLoader()), List.of(Stock.TTE), List.of(TimeFrame.D));
            SliceDataContext slice = new SliceDataContext(
                    TimeTools.fromDateTimeStringToLong("2020-01-17T10:00:00", ZoneIdEnum.EUROPE_PARIS),
                    TimeTools.fromDateTimeStringToLong("2020-01-17T14:00:00", ZoneIdEnum.EUROPE_PARIS), full);

            assertThrows(IllegalStateException.class, () -> slice.getCandleTimeSerie(Stock.TTE, TimeFrame.D));
        }

        @Test
        @DisplayName("Devrait lever une IllegalArgumentException si la date de debut du slice est hors bornes")
        void shouldThrowExceptionWhenSliceStartIsBeforeParentStart() throws DataContextException {
            DataLoader dataloader = new DummyDataLoader();
            FullDataContext dataContextInDays = new FullDataContext(
                    TimeTools.fromDayStringToLong("2020-01-01", ZoneIdEnum.EUROPE_PARIS),
                    TimeTools.fromDayStringToLong("2020-01-30", ZoneIdEnum.EUROPE_PARIS),
                    new StubImputationStrategy(),
                    List.of(dataloader),
                    List.of(Stock.TTE),
                    List.of(TimeFrame.D)
            );

            long invalidStart = TimeTools.fromDayStringToLong("2019-01-10", ZoneIdEnum.EUROPE_PARIS);
            long validEnd = TimeTools.fromDayStringToLong("2020-01-20", ZoneIdEnum.EUROPE_PARIS);

            assertThrows(IllegalArgumentException.class,
                    () -> new SliceDataContext(invalidStart, validEnd, dataContextInDays));
        }

        @Test
        @DisplayName("Devrait lever une IllegalArgumentException si la date de fin du slice est hors bornes")
        void shouldThrowExceptionWhenSliceEndIsAfterParentEnd() throws DataContextException {
            DataLoader dataloader = new DummyDataLoader();
            FullDataContext dataContextInDays = new FullDataContext(
                    TimeTools.fromDayStringToLong("2020-01-01", ZoneIdEnum.EUROPE_PARIS),
                    TimeTools.fromDayStringToLong("2020-01-30", ZoneIdEnum.EUROPE_PARIS),
                    new StubImputationStrategy(),
                    List.of(dataloader),
                    List.of(Stock.TTE),
                    List.of(TimeFrame.D)
            );

            long validStart = TimeTools.fromDayStringToLong("2020-01-10", ZoneIdEnum.EUROPE_PARIS);
            long invalidEnd = TimeTools.fromDayStringToLong("2021-01-20", ZoneIdEnum.EUROPE_PARIS);

            assertThrows(IllegalArgumentException.class,
                    () -> new SliceDataContext(validStart, invalidEnd, dataContextInDays));
        }
    }
}