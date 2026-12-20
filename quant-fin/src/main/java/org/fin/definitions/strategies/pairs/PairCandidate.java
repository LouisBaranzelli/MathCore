package org.fin.definitions.strategies.pairs;

import org.fin.definitions.assets.Instrument;
import org.fin.definitions.strategies.Candidate;

/** Paire cointégrée retenue par {@link PairTradingStrategy#screen}. */
public class PairCandidate implements Candidate<PairTradingCalibration> {

    private final PairTradingCalibration pairTradingCalibration;
    private final long at;

    public PairCandidate(PairTradingCalibration pairTradingCalibration, long at){
        this.pairTradingCalibration = pairTradingCalibration;
        this.at = at;
    }

    @Override
    public PairTradingCalibration getCalibration() {
        return pairTradingCalibration;
    }

    @Override
    public long at() {
        return at;
    }

    @Override
    public Instrument getInstrument() {
        return pairTradingCalibration.hedge();
    }
}
