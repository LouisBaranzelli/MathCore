package org.fin.portfolio;

import org.fin.instruments.Instrument;
import org.fin.context.DataContext;

import java.util.Map;

public interface PortfolioState {
    double getCash();

    double getQuantity(Instrument instrument);

    Map<Instrument, Double> getPositions();

    double getNetAssetValue(DataContext dataContext);
}
