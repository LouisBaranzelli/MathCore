package org.fin.instruments;

import org.series.ZoneIdEnum;

public interface Instrument {
    String getTicker();
    String getLabel();
    ZoneIdEnum getZoneIdEnum();
}
