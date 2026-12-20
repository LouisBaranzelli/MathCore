package org.fin.strategies;

import java.util.List;

public class PurchaseContext<C extends Calibration, T extends Strategy<C>> {

    // Il ne peux pas y a voir 2 fois la meme enum d'instument
    //les map sont des clef d'instruments'

    public List<Candidate<C>> getCandidates() {
        return null;
    }

    public List<OpenPosition<C>> getOpenPositions() {
        return null;
    }

    void delete(Candidate<C> o){
    }

    void buy(Candidate<C> candidate){
        // remove from getCandidates
        // ad to purchase
    }




}
