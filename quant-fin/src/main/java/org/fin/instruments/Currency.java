package org.fin.instruments;

import lombok.Getter;

@Getter
public enum Currency {
    EUR("Euro", "€"),
    CHF("Franc Suisse", "CHF"),
    USD("US Dollar", "$"),
    GBP("British Pound", "£"),
    /** Penny, 1/100 de livre : unité des cours de la bourse de Londres. */
    GBX("Penny Sterling", "p"),
    CAD("Canadian Dollar", "CA$"),
    JPY("Japanese Yen", "¥");

    private final String name;
    private final String symbol;

    Currency(String name, String symbol) {
        this.name = name;
        this.symbol = symbol;
    }

}