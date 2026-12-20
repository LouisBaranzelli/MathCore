package org.fin.instruments;

import org.fin.instruments.InstrumentFactory;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InstrumentFactoryTest {

    @Test
    public void test(){
        Stock stock = Stock.MC;
        assertEquals(stock, InstrumentFactory.from(stock.name()));
    }
}