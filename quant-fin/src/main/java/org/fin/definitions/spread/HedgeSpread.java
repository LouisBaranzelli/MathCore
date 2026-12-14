package org.fin.definitions.spread;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.fin.definitions.candles.CandleSeriesOperations;
import org.fin.definitions.candles.CandleTimeSerie;
import org.series.InvalidTimeSerieException;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.DoubleTimeSerieOperations;

import java.util.stream.IntStream;

public class HedgeSpread {

    private static final Logger log = LogManager.getLogger(HedgeSpread.class);
    private static final String LOG_TAG = "[HEDGE SPREAD]";
    private final DoubleTimeSerie spreadTimeSerie;

    public HedgeSpread(CandleTimeSerie serie1, CandleTimeSerie serie2, double beta) throws InvalidTimeSerieException {
        log.debug("{} constructorEntry beta={}", LOG_TAG, beta);
        if (serie1 == null) {
            log.error("{} invalidArgument reason=nullSerie1", LOG_TAG);
            throw new NullPointerException("serie1 must not be null");
        }
        if (serie2 == null) {
            log.error("{} invalidArgument reason=nullSerie2", LOG_TAG);
            throw new NullPointerException("serie2 must not be null");
        }
        log.debug("{} argumentsValidated serie1Size={} serie2Size={} beta={}", LOG_TAG, serie1.size(), serie2.size(), beta);

        if (serie1.size() != serie2.size()){
            throw new IllegalArgumentException("serie1 and serie2 have different size");
        }
        if (serie1.getTimeFrame() != serie2.getTimeFrame()){
            throw new IllegalArgumentException("serie1 and serie2 have different timeframe");
        }
        boolean timeFrameMatch = IntStream.range(0, serie1.size()).allMatch(i -> serie1.getTimestamp(i) == serie2.getTimestamp(i));
        if (!timeFrameMatch){
            throw new IllegalArgumentException("timeframe differ");
        }

        DoubleTimeSerieOperations serie1Operation = new DoubleTimeSerieOperations(serie1.getCloseTimeSerie());
        DoubleTimeSerieOperations serie2Operation = new DoubleTimeSerieOperations(serie2.getCloseTimeSerie());
        DoubleTimeSerie serie2Beta = serie2Operation.multiply(beta);
        this.spreadTimeSerie = serie1Operation.minus(serie2Beta);
        log.info("{} constructorCompleted spreadSize={} beta={}", LOG_TAG, this.spreadTimeSerie.size(), beta);
    }


    public DoubleTimeSerie getSpreadTimeSerie() {
        log.debug("{} getCalculusCandleTimeSerie size={}", LOG_TAG, spreadTimeSerie.size());
        return spreadTimeSerie;
    }

}