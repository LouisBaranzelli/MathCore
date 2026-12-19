package org.fin.definitions.strategies.pairs;

import org.fin.definitions.assets.Instrument;

public record InstrumentPair(Instrument dependent, Instrument hedge){}
