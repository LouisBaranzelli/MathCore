package org.fin.candles;

import lombok.EqualsAndHashCode;
import org.fin.instruments.Instrument;
import org.fin.instruments.Stock;

import java.util.Random;

@EqualsAndHashCode
public class Candle implements Comparable<Candle> {

    private final Instrument instrument;
    private final long timestamp;
    private final double open;
    private final double high;
    private final double low;
    private final double close;
    private final double volume;

    private Candle(Instrument instrument,
                   long timestamp,
                   double open,
                   double high,
                   double low,
                   double close,
                   double volume) {

        this.instrument = instrument;
        this.timestamp = timestamp;
        this.open = open;
        this.high = high;
        this.low = low;
        this.close = close;
        this.volume = volume;
    }


    public static Candle ofAny(Instrument instrument,
                                 long timestamp,
                                 double open,
                                 double high,
                                 double low,
                                 double close,
                                 double volume) {
        return new Candle(instrument, timestamp, open, high, low, close, volume);
    }


    public static Candle ofPrice(Instrument instrument,
                                 long timestamp,
                                 double open,
                                 double high,
                                 double low,
                                 double close,
                                 double volume) {

        if (high < open || high < close || high < low) {
            throw new IllegalArgumentException("Le prix 'high' (" + high + ") doit être supérieur ou égal aux autres prix.");
        }
        if (low > open || low > close || low > high) {
            throw new IllegalArgumentException("Le prix 'low' (" + low + ") doit être inférieur ou égal aux autres prix.");
        }
        if (open < 0 || close < 0 || high < 0 || low < 0 || volume < 0) {
            throw new IllegalArgumentException("Les prix et le volume doivent être positifs.");
        }

        return new Candle(instrument, timestamp, open, high, low, close, volume);
    }


    public boolean isBullish() {
        return close > open;
    }

    public boolean isBearish() {
        return close < open;
    }

    public double getReturn() {
        if (open == 0.0) return 0.0;
        return (close - open) / open;
    }

    public double getRange() {
        return high - low;
    }

    public double getBodySize() {
        return Math.abs(close - open);
    }

    @Override
    public int compareTo(Candle o) {
        return Long.compare(timestamp, o.timestamp);
    }
    public static Candle randomCandle(long timestamp){
        return Candle.randomCandle(timestamp, Stock.SU);
    }

    public static Candle randomCandle(long timestamp, Instrument instrument){
        Random random = new Random();
        double high = random.nextDouble();
        double low = high / 2;
        double open = (high - low) * 0.3 + low;
        double close = (high - low) * 0.5 + low;

        return  Candle.ofPrice(instrument, timestamp, open,  high,  low, close,  random.nextDouble());
    }

    public Instrument instrument() {
        return instrument;
    }

    public long timestamp() {
        return timestamp;
    }

    public double open() {
        return open;
    }

    public double high() {
        return high;
    }

    public double low() {
        return low;
    }

    public double close() {
        return close;
    }

    public double volume() {
        return volume;
    }
}