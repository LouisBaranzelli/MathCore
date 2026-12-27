package org.data.yahoofinance;

import org.data.csv.CsvInstrumentDataBase;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.DataContext;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.context.SliceDataContext;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests contre le vrai Yahoo, à lancer à la main : {@code -Dyahoo.live=true}.
 * <p>
 * Yahoo ne garde les heures que 730 jours : les dates en HR seront à avancer avant novembre 2028.
 */
@EnabledIfSystemProperty(named = "yahoo.live", matches = "true", disabledReason = "Appelle le vrai Yahoo : lancer avec -Dyahoo.live=true")
@DisplayName("Vrai Yahoo : France, Royaume-Uni, États-Unis")
class YahooLiveTest {

    private static final Instrument PARIS = Stock.TTE;
    private static final Instrument LONDON = Stock.HSBA;
    private static final Instrument NEW_YORK = Stock.AAPL;

    @TempDir
    Path csvDirectory;

    @Test
    @DisplayName("Les trois pays se chargent en D et WK sur les mêmes dates")
    void shouldLoadThreeCountries() throws DataContextException {
        FullDataContext context = load("2026-03-01T12:00:00", "2026-06-01T00:00:00", List.of(TimeFrame.D, TimeFrame.WK), PARIS, LONDON, NEW_YORK);

        assertEquals(60, context.getSize(TimeFrame.D));
        assertEquals(13, context.getSize(TimeFrame.WK));
        assertEquals(dates(context, PARIS, TimeFrame.D), dates(context, NEW_YORK, TimeFrame.D));
    }

    // Fin en séance : Londres n'a pas de bougie à 17 h.
    @Test
    @DisplayName("Paris et Londres se chargent en WK, D et HR, puis se découpent sur les mêmes dates")
    void shouldSliceParisAndLondon() throws DataContextException {
        FullDataContext context = load("2026-10-18T12:00:00", "2026-11-13T15:59:00", List.of(TimeFrame.WK, TimeFrame.D, TimeFrame.HR), PARIS, LONDON);

        DataContext slice = new SliceDataContext(utc("2026-10-27T00:00:00"), utc("2026-11-10T13:20:00"), context);

        assertEquals(Instant.parse("2026-11-10T12:00:00Z"), dates(slice, PARIS, TimeFrame.HR).getLast());
        assertEquals(Instant.parse("2026-11-09T00:00:00Z"), dates(slice, PARIS, TimeFrame.D).getLast());
        assertEquals(Instant.parse("2026-11-06T00:00:00Z"), dates(slice, PARIS, TimeFrame.WK).getLast());
        assertEquals(dates(slice, PARIS, TimeFrame.HR), dates(slice, LONDON, TimeFrame.HR));
    }

    private FullDataContext load(String start, String end, List<TimeFrame> timeFrames, Instrument... instruments) throws DataContextException {
        CsvInstrumentDataBase csv = new CsvInstrumentDataBase(csvDirectory);
        return new FullDataContext(utc(start), utc(end), new LastObservationCarriedForwardStrategy(Duration.ofDays(5).toSeconds(), 0.0),
                List.of(csv, new YahooFinanceLoader(csv, csv)), List.of(instruments), timeFrames);
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }

    /** Dates en UTC : le jour en D et WK, l'ouverture de la bougie en HR. */
    private static List<Instant> dates(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size()).mapToObj(serie::getTimestamp).map(TimeTools::fromLongToInstant).toList();
    }
}
