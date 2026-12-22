package org.fin.strategies.pairs;

import org.fin.instruments.Instrument;

/** Orientation d'une régression : {@code dependent} expliqué par {@code hedge}. */
public record InstrumentPair(Instrument dependent, Instrument hedge) {

    /** Orientation inverse : hedge expliqué par dependent. */
    public InstrumentPair reversed() {
        return new InstrumentPair(hedge, dependent);
    }
}
