package org.fin.instruments;

public interface GeographicInstrument extends Purchasable {
    Country getCountry();
    Currency getCurrency();
}