package org.fin.loading;

import org.fin.calendar.AlignerService;
import org.fin.calendar.CandleTimestamps;

import org.fin.loading.LoadingException;
import org.fin.loading.DataContainer;
import org.fin.instruments.Instrument;
import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.candles.CompositeCandleTimeSerie;
import org.series.InvalidTimeSerieException;
import org.series.TimeTools;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeFrameAligner;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class DataContainerFactory {

    private static final Logger log = LoggerFactory.getLogger(DataContainerFactory.class);
    private static final String LOG_TAG = "[DATA CONTAINER FACTORY]";

    /** Part maximale par défaut des dates de la grille à compléter, par instrument et par unité de temps. */
    public static final double DEFAULT_MAX_COMPLETED_SHARE = 0.05;

    private final DataLoader[] dataLoaders;
    private final ImputationStrategy imputationStrategy;
    private final double maxCompletedShare;

    /** Factory avec le seuil {@link #DEFAULT_MAX_COMPLETED_SHARE}. */
    public DataContainerFactory(ImputationStrategy imputationStrategy, DataLoader... loaders){
        this(imputationStrategy, DEFAULT_MAX_COMPLETED_SHARE, loaders);
    }

    /** @param maxCompletedShare part maximale des dates de la grille que l'imputation peut compléter, dans [0, 1] */
    public DataContainerFactory(ImputationStrategy imputationStrategy, double maxCompletedShare, DataLoader... loaders){
        if (!(maxCompletedShare >= 0 && maxCompletedShare <= 1)) {
            log.error("{} invalidArgument reason=shareOutOfRange maxCompletedShare={}", LOG_TAG, maxCompletedShare);
            throw new IllegalArgumentException("maxCompletedShare must be in [0, 1]");
        }
        this.maxCompletedShare = maxCompletedShare;
        this.dataLoaders = loaders;
        this.imputationStrategy = imputationStrategy;
    }

    /**
     * Charge {@code instrument} entre {@code start} et {@code end} et pose ses séries sur les grilles fournies.
     * <p>
     * Les loaders sont interrogés jusqu'à la dernière bougie utile à la grille, pas jusqu'à {@code end} : avant l'ouverture,
     * la bougie {@code D} du jour n'existe pas encore, et l'exiger ferait échouer le chargement.
     *
     * @param timeGrids grille de chaque unité de temps, en dates communes (voir {@link CandleTimestamps})
     * @throws IncompleteDataException si plus de {@code maxCompletedShare} des dates d'une grille manquent, ou si
     *                                 l'imputation ne peut pas compléter une date
     * @throws NotLastDataException    si la dernière bougie attendue de l'instrument manque, quel que soit {@code maxCompletedShare}
     * @throws LoadingException        si aucun loader ne répond
     */
    public  DataContainer create(long start, long end, Instrument instrument, Map<TimeFrame, TimeGrid> timeGrids) throws LoadingException {
        DataContainer dataContainer = new DataContainer(instrument);
        for (TimeFrame timeFrame : timeGrids.keySet()) {

            ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
            TimeGrid grid = timeGrids.get(timeFrame);
            TimeFrameAligner aligner = AlignerService.get(instrument);
            long roundStart = TimeTools.fromZonedDateTimeToLong(aligner.alignCeil(TimeTools.fromLongToZonedDateTime(start, zoneId), timeFrame));
            TimeGrid instrumentGrid = AlignerService.getExpectedGrid(instrument, timeFrame, start, end);
            // -1 : la grille se termine avant la première bougie attendue de l'instrument.
            int lastIndex = instrumentGrid.floorIndex(grid.getTimeStamp(grid.size() - 1));
            long lastDate = instrumentGrid.getTimeStamp(Math.max(0, lastIndex));
            long roundEnd = CandleTimestamps.toLocalTimestamp(lastDate, timeFrame, zoneId);

            // Les loaders travaillent en heure locale ; la conversion en dates communes se fait ici, une seule fois.
            ZoneId gridZone = CandleTimestamps.readingZone(timeFrame, zoneId);
            List<Candle> candles = useLoaders(instrument, timeFrame, roundStart, roundEnd);

            Observation[] opens = new Observation[candles.size()];
            Observation[] closes = new Observation[candles.size()];
            Observation[] highs = new Observation[candles.size()];
            Observation[] lows = new Observation[candles.size()];
            Observation[] volumes = new Observation[candles.size()];

            for (int i = 0; i < candles.size(); i++) {
                long dateTime = CandleTimestamps.toCommonTimestamp(candles.get(i).timestamp(), timeFrame, zoneId);
                opens[i] = new RawObservation(dateTime, candles.get(i).open(), gridZone);
                closes[i] = new RawObservation(dateTime, candles.get(i).close(), gridZone);
                highs[i] = new RawObservation(dateTime, candles.get(i).high(), gridZone);
                lows[i] = new RawObservation(dateTime, candles.get(i).low(), gridZone);
                volumes[i] = new RawObservation(dateTime, candles.get(i).volume(), gridZone);
            }
            checkCompletedShare(instrument, timeFrame, closes, grid);
            checkLastDate(instrument, timeFrame, closes, lastIndex, lastDate);
            TimeSeriesAligner seriesAligner = new TimeSeriesAligner(imputationStrategy);

            try {
                DoubleTimeSerie openTs = seriesAligner.align(opens, grid);
                DoubleTimeSerie closeTs = seriesAligner.align(closes, grid);
                DoubleTimeSerie highsTs = seriesAligner.align(highs, grid);
                DoubleTimeSerie lowsTs = seriesAligner.align(lows, grid);
                DoubleTimeSerie volumeTs = seriesAligner.align(volumes, grid);

                CandleTimeSerie candleTimeSerie = new CompositeCandleTimeSerie(instrument, timeFrame, openTs, highsTs, lowsTs, closeTs, volumeTs);
                dataContainer.addData(candleTimeSerie);
            } catch (InvalidTimeSerieException e) {
                throw new IncompleteDataException(String.format("%s %s: %s", instrument.getTicker(), timeFrame, e.getMessage()));
            }

        }
        return  dataContainer;
    }

    /** Seule une bougie datée exactement comme la grille compte comme présente. */
    private void checkCompletedShare(Instrument instrument, TimeFrame timeFrame, Observation[] observations, TimeGrid grid) throws IncompleteDataException {
        Set<Long> available = Arrays.stream(observations).map(Observation::getDateTime).collect(Collectors.toSet());
        long completed = IntStream.range(0, grid.size()).filter(i -> !available.contains(grid.getTimeStamp(i))).count();
        double share = (double) completed / grid.size();
        if (share > maxCompletedShare) {
            log.error("{} tooManyMissingDates ticker={} timeFrame={} missing={} size={}", LOG_TAG, instrument.getTicker(), timeFrame, completed, grid.size());
            throw new IncompleteDataException(String.format(Locale.ROOT, "%s %s: %d of %d dates missing (%.1f %%), maximum is %.1f %%",
                    instrument.getTicker(), timeFrame, completed, grid.size(), 100 * share, 100 * maxCompletedShare));
        }
        if (completed > 0) {
            log.warn("{} datesCompleted ticker={} timeFrame={} missing={} size={}", LOG_TAG, instrument.getTicker(), timeFrame, completed, grid.size());
        }
    }

    /**
     * La dernière bougie de l'instrument n'est jamais complétée : ce serait présenter un ancien prix comme le prix actuel.
     * En union, la grille peut finir quand la bourse de l'instrument est fermée : on attend alors sa propre dernière date.
     *
     * @param lastIndex index de {@code expected} dans les dates théoriques du seul instrument, -1 si aucune n'est attendue
     * @param expected  date commune de la dernière bougie attendue
     */
    private static void checkLastDate(Instrument instrument, TimeFrame timeFrame, Observation[] observations, int lastIndex, long expected) throws NotLastDataException {
        if (lastIndex < 0) {
            return; // l'instrument n'a encore aucune bougie attendue
        }
        if (Arrays.stream(observations).anyMatch(observation -> observation.getDateTime() == expected)) {
            return;
        }
        ZoneId zone = CandleTimestamps.readingZone(timeFrame, instrument.getZoneIdEnum().getZoneId());
        // Le loader peut fournir une bougie encore ouverte, au-delà de la grille : elle ne compte pas.
        String lastReceived = Arrays.stream(observations).map(Observation::getDateTime).filter(date -> date < expected).max(Long::compare)
                .map(date -> TimeTools.fromLongToZonedDateTime(date, zone).toString())
                .orElse("none");
        String expectedDate = TimeTools.fromLongToZonedDateTime(expected, zone).toString();
        log.error("{} lastCandleMissing ticker={} timeFrame={} expected={} lastReceived={}", LOG_TAG, instrument.getTicker(), timeFrame, expectedDate, lastReceived);
        throw new NotLastDataException(String.format("%s %s: last candle missing, expected %s, last received %s",
                instrument.getTicker(), timeFrame, expectedDate, lastReceived));
    }

    private List<Candle> useLoaders(Instrument instrument, TimeFrame timeFrame, long start, long end) throws LoadingException {
        List<Candle> outputs = new ArrayList<>();
        StringBuilder stringBuilder = new StringBuilder();
        for (DataLoader loader: dataLoaders){
            try {
                outputs.addAll(loader.load(start, end, instrument,timeFrame));
                return outputs;
            } catch (LoadingException e) {
                stringBuilder.append(e.getMessage());
                stringBuilder.append(";");
            }
        }

        throw new LoadingException(stringBuilder.toString());


    }
}
