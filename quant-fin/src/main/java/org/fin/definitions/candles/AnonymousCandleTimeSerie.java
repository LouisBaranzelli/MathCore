package org.fin.definitions.candles;

import org.fin.definitions.assets.Instrument;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.TimeFrame;

public class AnonymousCandleTimeSerie extends CompositeCandleTimeSerie{
    public AnonymousCandleTimeSerie(TimeFrame timeFrame, DoubleTimeSerie openTimeSerie, DoubleTimeSerie highTimeSerie, DoubleTimeSerie lowTimeSerie, DoubleTimeSerie closeTimeSerie, DoubleTimeSerie volumeTimeSerie) {
        super(null, timeFrame, openTimeSerie, highTimeSerie, lowTimeSerie, closeTimeSerie, volumeTimeSerie);
    }
}
