package org.fin.definitions.strategies;

import org.fin.definitions.candles.Candle;

public record OpenPosition<C extends Calibration>(Candle purchase, C calibration) {

}
