package org.data.yahoofinance;

import org.data.csv.CsvInstrumentDataBase;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.CommonGridMode;
import org.fin.context.DataContext;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.instruments.GeographicInstrument;
import org.fin.instruments.Instrument;
import org.fin.loading.DataContainerFactory;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Chaîne de chargement complète des tests de contexte : CSV, puis Yahoo simulé, puis report de la dernière valeur connue.
 * Les bornes se donnent en UTC.
 */
final class YahooContexts {

    /** Couvre un week-end de Pâques, du jeudi soir au mardi. */
    private static final Duration TOLERANCE = Duration.ofDays(5);

    private final SimulatedYahoo yahoo;
    private final CsvInstrumentDataBase csv;
    private CommonGridMode mode = CommonGridMode.INTERSECTION;
    private double maxCompletedShare = DataContainerFactory.DEFAULT_MAX_COMPLETED_SHARE;
    private Duration tolerance = TOLERANCE;

    YahooContexts(SimulatedYahoo yahoo, Path csvDirectory) {
        this.yahoo = yahoo;
        this.csv = new CsvInstrumentDataBase(csvDirectory);
    }

    YahooContexts union() {
        mode = CommonGridMode.UNION;
        return this;
    }

    YahooContexts maxCompletedShare(double share) {
        maxCompletedShare = share;
        return this;
    }

    YahooContexts tolerance(Duration duration) {
        tolerance = duration;
        return this;
    }

    FullDataContext load(String start, String end, List<TimeFrame> timeFrames, Instrument... instruments) throws DataContextException {
        return new FullDataContext(utc(start), utc(end),
                new LastObservationCarriedForwardStrategy(tolerance.toSeconds(), 0.0),
                List.of(csv, new YahooFinanceLoader(yahoo, yahoo.clock(), csv, csv)),
                List.of(instruments), timeFrames, mode, maxCompletedShare);
    }

    static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }

    /** Dates d'une série en UTC : le jour en D et WK, l'ouverture de la bougie en intraday. */
    static List<Instant> dates(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size()).mapToObj(serie::getTimestamp).map(TimeTools::fromLongToInstant).toList();
    }

    static List<LocalDate> days(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        return dates(context, instrument, timeFrame).stream().map(date -> date.atZone(ZoneOffset.UTC).toLocalDate()).toList();
    }

    static List<Double> closes(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size()).mapToObj(i -> serie.getCandle(i).close()).toList();
    }

    /** Clôture affichée à une date, lue en UTC. */
    static double closeAt(DataContext context, Instrument instrument, TimeFrame timeFrame, String date) {
        return closes(context, instrument, timeFrame).get(dates(context, instrument, timeFrame).indexOf(Instant.parse(date + "Z")));
    }

    /** Prix attendu en D : celui de la clôture réelle de la séance. */
    static double dailyClose(GeographicInstrument instrument, LocalDate day) {
        return SimulatedYahoo.priceAt(SimulatedYahoo.sessionClose(instrument, day));
    }
}
