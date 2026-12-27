package org.fin.instruments;

import lombok.Getter;

public enum Country {
    FR("France", Zone.EUROPE),
    DE("Allemagne", Zone.EUROPE),
    IT("Italie", Zone.EUROPE),
    ES("Espagne", Zone.EUROPE),
    BE("Belgique", Zone.EUROPE),
    CH("Suisse", Zone.EUROPE),
    NL("Pays-Bas", Zone.EUROPE),
    GB("Royaume-Uni", Zone.EUROPE),
    US("États-Unis", Zone.AMERICA),
    CA("Canada", Zone.AMERICA);

    @Getter
    private final String name;

    @Getter
    private final Zone zone;

    Country(String name, Zone zone) {
        this.name = name;
        this.zone = zone;
    }
}
