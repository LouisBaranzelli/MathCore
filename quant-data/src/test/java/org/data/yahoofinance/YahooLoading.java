package org.data.yahoofinance;

import org.data.csv.CsvInstrumentDataBase;
import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.context.CommonGridMode;
import org.fin.context.DataContext;
import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.instruments.Instrument;
import org.fin.loading.DataContainerFactory;
import org.fin.loading.DataLoader;
import org.fin.loading.LoadingException;
import org.series.TimeTools;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

/** Chargement d'un contexte comme en production : CSV, puis vrai Yahoo, puis report de la dernière valeur connue. */
final class YahooLoading {

    /** Couvre un week-end de Pâques, du jeudi soir au mardi. */
    private static final Duration TOLERANCE = Duration.ofDays(5);

    private final CsvInstrumentDataBase csv;
    private CommonGridMode mode = CommonGridMode.INTERSECTION;
    private double maxCompletedShare = DataContainerFactory.DEFAULT_MAX_COMPLETED_SHARE;
    private Instrument holed;
    private Set<LocalDate> removedDays = Set.of();

    YahooLoading(Path csvDirectory) {
        this.csv = new CsvInstrumentDataBase(csvDirectory);
    }

    YahooLoading mode(CommonGridMode gridMode) {
        mode = gridMode;
        return this;
    }

    YahooLoading maxCompletedShare(double share) {
        maxCompletedShare = share;
        return this;
    }

    /** Retire des bougies aux vraies données de Yahoo, pour avoir un nombre exact de dates à compléter. */
    YahooLoading without(Instrument instrument, List<LocalDate> days) {
        holed = instrument;
        removedDays = Set.copyOf(days);
        return this;
    }

    FullDataContext load(Instant start, Instant end, List<TimeFrame> timeFrames, List<Instrument> instruments) throws DataContextException {
        List<DataLoader> loaders = List.of(new HoledLoader(csv), new HoledLoader(new YahooFinanceLoader(csv, csv)));
        return new FullDataContext(start.getEpochSecond(), end.getEpochSecond(),
                new LastObservationCarriedForwardStrategy(TOLERANCE.toSeconds(), 0.0), loaders, instruments, timeFrames, mode, maxCompletedShare);
    }

    static List<Instant> dates(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size()).mapToObj(serie::getTimestamp).map(TimeTools::fromLongToInstant).toList();
    }

    static List<Double> closes(DataContext context, Instrument instrument, TimeFrame timeFrame) {
        CandleTimeSerie serie = context.getCandleTimeSerie(instrument, timeFrame);
        return IntStream.range(0, serie.size()).mapToObj(i -> serie.getCandle(i).close()).toList();
    }

    private final class HoledLoader implements DataLoader {

        private final DataLoader source;

        private HoledLoader(DataLoader source) {
            this.source = source;
        }

        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) throws LoadingException {
            return source.load(start, end, instrument, timeFrame).stream()
                    .filter(candle -> !(instrument.equals(holed) && removedDays.contains(dayOf(candle, instrument))))
                    .toList();
        }

        private static LocalDate dayOf(Candle candle, Instrument instrument) {
            return TimeTools.fromLongToZonedDateTime(candle.timestamp(), instrument.getZoneIdEnum().getZoneId()).toLocalDate();
        }

        @Override
        public String getLabel() {
            return source.getLabel();
        }

        @Override
        public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> candles) {
            // déjà fait par la source
        }
    }
}
