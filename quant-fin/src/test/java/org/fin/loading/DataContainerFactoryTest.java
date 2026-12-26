package org.fin.loading;

import org.fin.calendar.AlignerService;
import org.fin.loading.LoadingException;
import org.fin.loading.DataContainer;
import org.fin.instruments.Stock;
import org.fin.loading.DataContainerFactory;
import org.fin.loading.DataLoader;
import org.fin.loading.DummyDataLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.time.ZonedDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DataContainerFactoryTest {

    @Test
    @DisplayName("Creation d'un  data container  horaire: doit retourner la bonne taille")
    public void testCeationHourTick() throws LoadingException {

        DataLoader dummyLoader = new DummyDataLoader();
        ImputationStrategy imputationStrategy = new StubImputationStrategy();
        // Mercredi 1er Janvier 20204
        DataContainerFactory dataContainerFactory = new DataContainerFactory(imputationStrategy ,dummyLoader);
        long start = TimeTools.fromDateTimeStringToLong("2020-01-01T09:00:00", ZoneIdEnum.EUROPE_PARIS);
        long end = TimeTools.fromDateTimeStringToLong("2020-01-30T09:00:00", ZoneIdEnum.EUROPE_PARIS);
        DataContainer tteDataContainer = create(dataContainerFactory, start, end, TimeFrame.HR);
        ZonedDateTime firstDateTime = TimeTools.fromLongToZonedDateTime(tteDataContainer.getCandleTimeSerie(TimeFrame.HR).getFirst().timestamp(), ZoneIdEnum.EUROPE_PARIS.getZoneId());
        assertEquals(2, firstDateTime.getDayOfMonth());
        assertEquals(9, firstDateTime.getHour());
        assertEquals(0, firstDateTime.getMinute());

        tteDataContainer = create(dataContainerFactory, start, end, TimeFrame.MI5);
        firstDateTime = TimeTools.fromLongToZonedDateTime(tteDataContainer.getCandleTimeSerie(TimeFrame.MI5).getFirst().timestamp(), ZoneIdEnum.EUROPE_PARIS.getZoneId());
        assertEquals(2, firstDateTime.getDayOfMonth());
        assertEquals(9, firstDateTime.getHour());
        assertEquals(0, firstDateTime.getMinute());

        start = TimeTools.fromDayStringToLong("2019-12-31", ZoneIdEnum.EUROPE_PARIS);
        tteDataContainer = create(dataContainerFactory, start, end, TimeFrame.MI5);
        firstDateTime = TimeTools.fromLongToZonedDateTime(tteDataContainer.getCandleTimeSerie(TimeFrame.MI5).getFirst().timestamp(), ZoneIdEnum.EUROPE_PARIS.getZoneId());
        assertEquals(31, firstDateTime.getDayOfMonth());
        assertEquals(9, firstDateTime.getHour());
        assertEquals(0, firstDateTime.getMinute());

        start = TimeTools.fromDateTimeStringToLong("2020-01-02T09:05:00", ZoneIdEnum.EUROPE_PARIS);
        tteDataContainer = create(dataContainerFactory, start, end, TimeFrame.MI5);
        firstDateTime = TimeTools.fromLongToZonedDateTime(tteDataContainer.getCandleTimeSerie(TimeFrame.MI5).getFirst().timestamp(), ZoneIdEnum.EUROPE_PARIS.getZoneId());
        assertEquals(2, firstDateTime.getDayOfMonth());
        assertEquals(9, firstDateTime.getHour());
        assertEquals(5, firstDateTime.getMinute());

    }

    private static DataContainer create(DataContainerFactory factory, long start, long end, TimeFrame timeFrame) throws LoadingException {
        return factory.create(start, end, Stock.TTE, Map.of(timeFrame, AlignerService.getExpectedGrid(Stock.TTE, timeFrame, start, end)));
    }
}
