package org.fin.definitions.candles;

import org.fin.definitions.assets.Instrument;
import org.fin.definitions.spread.HedgeSpread;
import org.math.vector.Vector;
import org.series.InvalidTimeSerieException;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

public abstract class CalculusCandleTimeSerie implements CandleTimeSerie {


    private final Logger log = LoggerFactory.getLogger(CalculusCandleTimeSerie.class);


    protected abstract CandleTimeSerie getCalculusCandleTimeSerie();

    @Override
    public Candle getCandle(int index) {
        return getCalculusCandleTimeSerie().getCandle(index);
    }

    @Override
    public DoubleTimeSerie getOpenTimeSerie() {
        return getCalculusCandleTimeSerie().getOpenTimeSerie();
    }

    @Override
    public DoubleTimeSerie getCloseTimeSerie() {
        return getCalculusCandleTimeSerie().getCloseTimeSerie();
    }

    @Override
    public DoubleTimeSerie getHighTimeSerie() {
        return getCalculusCandleTimeSerie().getHighTimeSerie();
    }

    @Override
    public DoubleTimeSerie getLowTimeSerie() {
        return getCalculusCandleTimeSerie().getLowTimeSerie();
    }

    @Override
    public DoubleTimeSerie getVolumeTimeSerie() {
        return getCalculusCandleTimeSerie();
    }

    @Override
    public Instrument getInstrument() {
        return getCalculusCandleTimeSerie().getInstrument();
    }

    @Override
    public TimeFrame getTimeFrame() {
        return getCalculusCandleTimeSerie().getTimeFrame();
    }

    @Override
    public Vector toVector() {
        return getCalculusCandleTimeSerie().toVector();
    }
}
