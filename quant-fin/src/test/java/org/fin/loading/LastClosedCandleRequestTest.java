package org.fin.loading;

import org.fin.candles.Candle;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Vérifie la fin demandée aux loaders : la bougie en cours, ou pas encore ouverte, ne doit pas être exigée. */
@DisplayName("Fin demandée aux loaders")
class LastClosedCandleRequestTest {

    // Mercredi 16/12/2026 (vendredi 18 en WK), heures de fin en UTC, fin demandée en heure locale. Une bougie D est clôturée à minuit UTC.
    @ParameterizedTest(name = "{0} {1} à {2} : {3}")
    @CsvSource({
            "TTE,  D,  2026-12-16T00:00:00, 2026-12-15T00:00", "TTE,  D,  2026-12-16T07:30:00, 2026-12-15T00:00",
            "TTE,  D,  2026-12-16T14:00:00, 2026-12-15T00:00", "HSBA, D,  2026-12-16T07:30:00, 2026-12-15T00:00",
            "AAPL, D,  2026-12-16T10:00:00, 2026-12-15T00:00", "AAPL, D,  2026-12-16T00:00:00, 2026-12-15T00:00",
            "TTE,  HR, 2026-12-16T07:30:00, 2026-12-15T17:00", "TTE,  HR, 2026-12-16T09:30:00, 2026-12-16T09:00",
            "AAPL, HR, 2026-12-16T15:31:00, 2026-12-16T09:30", "TTE,  WK, 2026-12-18T07:30:00, 2026-12-11T00:00"
    })
    @DisplayName("Les loaders sont interrogés jusqu'à la dernière bougie clôturée")
    void shouldRequestLastClosedCandle(Stock stock, TimeFrame timeFrame, String end, String expected) throws DataContextException {
        RecordingLoader loader = new RecordingLoader();

        new FullDataContext(utc("2026-11-26T23:00:00"), utc(end), new StubImputationStrategy(), List.of(loader), List.of(stock), List.of(timeFrame));

        assertEquals(List.of(LocalDateTime.parse(expected)), loader.requestedEnds);
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }

    /** Sert les bougies de {@link DummyDataLoader} et note la fin demandée, en heure locale. */
    private static final class RecordingLoader extends DummyDataLoader {
        private final List<LocalDateTime> requestedEnds = new ArrayList<>();

        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) throws LoadingException {
            requestedEnds.add(TimeTools.fromLongToZonedDateTime(end, instrument.getZoneIdEnum().getZoneId()).toLocalDateTime());
            return super.load(start, end, instrument, timeFrame);
        }
    }
}
