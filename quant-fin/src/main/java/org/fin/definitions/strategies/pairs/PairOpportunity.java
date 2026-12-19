package org.fin.definitions.strategies.pairs;

import org.fin.definitions.assets.Instrument;
import org.fin.definitions.strategies.Calibration;
import org.fin.definitions.strategies.Opportunity;
import org.fin.definitions.strategies.Side;
import org.series.timeserie.TimeFrame;

public class PairOpportunity implements Opportunity<PairTradingCalibration> {

    private final PairTradingCalibration pairTradingCalibration;
    private final long at;
    private final TimeFrame timeFrame;

    public PairOpportunity(PairTradingCalibration pairTradingCalibration, long at, TimeFrame timeFrame){
        this.pairTradingCalibration = pairTradingCalibration;
        this.at = at;
        this.timeFrame = timeFrame;
    }

    @Override
    public PairTradingCalibration getCalibration() {
        return pairTradingCalibration;
    }

    @Override
    public Side getSide() {
        return this.getCalibration().beta() < 0 ? Side.LONG:Side.SHORT;
    }

    @Override
    public long at() {
        return at;
    }

    @Override
    public Instrument getInstrument() {
        return pairTradingCalibration.hedge();
    }

    @Override
    public TimeFrame timeFrame() {
        return timeFrame;
    }
}
