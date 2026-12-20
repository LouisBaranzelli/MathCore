package org.fin.strategies.pairs;

import org.fin.instruments.Instrument;

public record InstrumentPair(Instrument dependent, Instrument hedge){}
