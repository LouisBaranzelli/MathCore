package org.fin.definitions.strategies;

import org.fin.definitions.history.DataContext;

import java.util.List;
import java.util.Optional;

public interface PurchaseStrategy<C extends Calibration> {

    List<Opportunity<C>> chase(DataContext history);

    boolean isStillValid(C calibration, DataContext history);

    /** Force de l'opportunité à cet instant, de 0 à 1 (ex. dérivée du |z-score|). */
    double strength(C calibration, DataContext history);

    double sellPressure(OpenPosition<C> position, DataContext history);

    PurchaseSignal getSignal(C calibration, double force);



}
