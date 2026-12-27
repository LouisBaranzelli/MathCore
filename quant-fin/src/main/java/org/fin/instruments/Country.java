package org.fin.instruments;

import lombok.Getter;

public enum Country {
    FR("France"),
    DE("Allemagne"),
    IT("Italie"),
    ES("Espagne"),
    BE("Belgique"),
    CH("Suisse"),
    NL("Pays-Bas"),
    GB("Royaume-Uni"),
    US("États-Unis"),
    CA("Canada");

    @Getter
    private final String name;

    Country(String name) {
        this.name = name;
    }
}
