package org.fin.context;

import org.fin.loading.DataLoader;
import org.fin.loading.DummyDataLoader;
import org.fin.loading.VectorDataLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Tests d'initialisation du data context")
class FullDataContextTest {
    @Test
    @DisplayName("Devrait charger les données depuis le premier Dataloader s'il réussit")
    void shouldLoadFromPrimaryDataloaderWhenSuccessful() throws DataContextException {

        long start = TimeTools.fromDateTimeStringToLong("2023-02-23T00:00:00", ZoneIdEnum.EUROPE_PARIS);
        long end = TimeTools.fromDateTimeStringToLong("2023-02-24T00:00:00", ZoneIdEnum.UTC); // clôture de la bougie D du 23
        DataLoader dataloader = new DummyDataLoader();
        FullDataContext dataContext = new FullDataContext(start, end,new StubImputationStrategy(), List.of(dataloader), List.of(Stock.TTE, Stock.AI), List.of(TimeFrame.D, TimeFrame.HR));
        // Then
        assertEquals(2, dataContext.getInstruments().size());
        assertTrue(dataContext.getInstruments().contains(Stock.AI));
        assertDoesNotThrow(() -> {
            CandleTimeSerie candleTimeSerie = dataContext.getCandleTimeSerie(Stock.AI, TimeFrame.D);
            assertNotNull(candleTimeSerie, "La série temporelle ne devrait pas être null");
        });
        assertThrows(IllegalArgumentException.class, () -> dataContext.getCandleTimeSerie(Stock.AI, TimeFrame.MI30));
        assertThrows(IllegalArgumentException.class, () -> dataContext.getCandleTimeSerie(Stock.SAF, TimeFrame.D));


        FullDataContext dataContextInDays = new FullDataContext(TimeTools.fromDayStringToLong("2020-01-01", ZoneIdEnum.EUROPE_PARIS),
                TimeTools.fromDayStringToLong("2020-01-30", ZoneIdEnum.EUROPE_PARIS),new StubImputationStrategy(), List.of(dataloader),
                List.of(Stock.TTE, Stock.AI), List.of(TimeFrame.D, TimeFrame.HR));
        assertEquals(100., dataContextInDays.getPercentLoaded());
        assertEquals("Data context: 2 companies loaded (100.0 %), timeframes: 1 Day, 1 Hour, start date: 2020-01-01T00:00+01:00[Europe/Paris], end date: 2020-01-30T00:00+01:00[Europe/Paris]", dataContextInDays.getDescription());

    }

    // Mardi 21/02/2023 et vendredi 24/02/2023, heures UTC. En HR, la bougie de 13 h se clôture à 14 h.
    @ParameterizedTest(name = "{0}, fin {1} : dernière bougie {2}")
    @CsvSource({
            "D,  2023-02-21T14:00:00, 2023-02-20T00:00:00",
            "D,  2023-02-21T23:59:59, 2023-02-20T00:00:00",
            "D,  2023-02-22T00:00:00, 2023-02-21T00:00:00",
            "WK, 2023-02-24T20:00:00, 2023-02-17T00:00:00",
            "WK, 2023-02-27T00:00:00, 2023-02-24T00:00:00",
            "HR, 2023-02-21T13:59:59, 2023-02-21T12:00:00",
            "HR, 2023-02-21T14:00:00, 2023-02-21T13:00:00"
    })
    @DisplayName("La dernière bougie visible est la dernière clôturée à la fin du contexte")
    void shouldEndWithLastClosedCandle(TimeFrame timeFrame, String end, String expected) throws DataContextException {
        FullDataContext context = context(utc("2023-02-06T00:00:00"), utc(end), timeFrame, CommonGridMode.INTERSECTION);

        CandleTimeSerie serie = context.getCandleTimeSerie(Stock.AI, timeFrame);

        assertEquals(utc(expected), serie.getTimestamp(serie.size() - 1));
        assertEquals(serie.size(), context.getSize(timeFrame));
    }

    @ParameterizedTest
    @EnumSource(CommonGridMode.class)
    @DisplayName("La bougie en cours est cachée en union comme en intersection")
    void shouldHideOpenCandleInEveryGridMode(CommonGridMode gridMode) throws DataContextException {
        FullDataContext context = context(utc("2023-02-06T00:00:00"), utc("2023-02-21T14:00:00"), TimeFrame.D, gridMode);

        CandleTimeSerie serie = context.getCandleTimeSerie(Stock.AI, TimeFrame.D);

        assertEquals(utc("2023-02-20T00:00:00"), serie.getTimestamp(serie.size() - 1));
    }

    @Test
    @DisplayName("Une période sans aucune bougie clôturée est refusée")
    void shouldRejectPeriodWithoutClosedCandle() {
        DataContextException error = assertThrows(DataContextException.class,
                () -> context(utc("2023-02-20T23:00:00"), utc("2023-02-21T14:00:00"), TimeFrame.D, CommonGridMode.INTERSECTION));

        assertEquals("No closed D candle between start and end", error.getMessage());
    }

    /** Une bougie à chaque date attendue : DummyDataLoader ne date pas ses bougies WK du vendredi. */
    private static final class ExpectedDatesLoader extends DummyDataLoader {
        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) {
            return VectorDataLoader.validDates(instrument, timeFrame, start, end).stream().map(Candle::randomCandle).toList();
        }
    }

    private static FullDataContext context(long start, long end, TimeFrame timeFrame, CommonGridMode gridMode) throws DataContextException {
        return new FullDataContext(start, end, new StubImputationStrategy(), List.of(new ExpectedDatesLoader()),
                List.of(Stock.AI, Stock.TTE), List.of(timeFrame), gridMode, 1.0);
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }
}
