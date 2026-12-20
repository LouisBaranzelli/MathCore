package org.fin.instruments;

public interface FieldInstrument extends Purchasable {
    Field getField();
    Currency getCurrency();
}