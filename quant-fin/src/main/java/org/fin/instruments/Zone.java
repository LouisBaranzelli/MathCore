package org.fin.instruments;

import lombok.Getter;

/** Zone géographique, qui regroupe des {@link Country}. À ne pas confondre avec {@link org.series.ZoneIdEnum}, le fuseau horaire. */
public enum Zone {
    EUROPE("Europe"),
    AMERICA("Amérique");

    @Getter
    private final String label;

    Zone(String label) {
        this.label = label;
    }
}
