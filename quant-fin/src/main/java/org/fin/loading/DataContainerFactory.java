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
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.*;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public class DataContainerFactory {

    private final DataLoader[] dataLoaders;
    private final ImputationStrategy imputationStrategy;

    public DataContainerFactory(ImputationStrategy imputationStrategy, DataLoader... loaders){
        this.dataLoaders = loaders;
        this.imputationStrategy = imputationStrategy;
    }

    public  DataContainer create(Instrument instrument, Map<TimeFrame, TimeGrid> timeGrids) throws LoadingException {
        DataContainer dataContainer = new DataContainer(instrument);
        for (TimeFrame timeFrame : timeGrids.keySet()) {

            ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
//            TimeFrameAligner aligner = AlignerService.get(instrument);
//            long roundStart = TimeTools.fromZonedDateTimeToLong(aligner.alignCeil(TimeTools.fromLongToZonedDateTime(start, zoneId), timeFrame));
//            long roundEnd = TimeTools.fromZonedDateTimeToLong(aligner.alignFloor(TimeTools.fromLongToZonedDateTime(end, zoneId), timeFrame));

            // Les loaders travaillent en heure locale ; la conversion en dates communes se fait ici, une seule fois.
            ZoneId gridZone = CandleTimestamps.readingZone(timeFrame, zoneId);
            List<Candle> candles = useLoaders(instrument, timeFrame, timeGrids.get(timeFrame).getTimeStamp(0), timeGrids.get(timeFrame).getTimeStamp(timeGrids.get(timeFrame).size() - 1));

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
            Predicate<Long> timeGridValidDatePredicate = AlignerService.getValidDatePredicateBasedOnAligner(instrument, timeFrame);

            try {
                DoubleTimeSerie openTs = TimeSeriesFactory.create(opens,
                        imputationStrategy,
                        timeFrame,
                        timeGridValidDatePredicate
                );

                DoubleTimeSerie closeTs = TimeSeriesFactory.create(closes,
                        imputationStrategy,
                        timeFrame,
                        timeGridValidDatePredicate);

                DoubleTimeSerie highsTs = TimeSeriesFactory.create(highs,
                        imputationStrategy,
                        timeFrame,
                        timeGridValidDatePredicate);

                DoubleTimeSerie lowsTs = TimeSeriesFactory.create(lows,
                        imputationStrategy,
                        timeFrame,
                        timeGridValidDatePredicate);

                DoubleTimeSerie volumeTs = TimeSeriesFactory.create(volumes,
                        imputationStrategy,
                        timeFrame,
                        timeGridValidDatePredicate);

                CandleTimeSerie candleTimeSerie = new CompositeCandleTimeSerie(instrument, timeFrame, openTs, highsTs, lowsTs, closeTs, volumeTs);
                dataContainer.addData(candleTimeSerie);
            } catch (InvalidTimeSerieException e) {
                throw new LoadingException(e.getMessage());
            }

        }
        return  dataContainer;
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
