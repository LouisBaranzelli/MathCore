package org.fin.strategies;

import javax.naming.Context;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public class StrategiesExecutor<C extends Calibration, S extends Strategy<C>> {

    public final S strategy;
    public double purchaseThreshold;

    public StrategiesExecutor(S strategy, double purchaseThreshold){
        this.strategy = strategy;
        this.purchaseThreshold = purchaseThreshold;
    }

    List<Candidate<C>> screen(Context context){
        return null;
    }

    private List<Candidate<C>> unvalidCandidates(Context context,  List<Candidate<C>> candidates){
        return null;
    }

    private List<OpenPosition<C>> getNewPurchase(Context context, List<Candidate<C>> candidate){
        return null;
    }

    List<OpenPosition<C>> execute(PurchaseContext<C, S> purchaseContext, Context context){
        List<Candidate<C>> toremove = unvalidCandidates(context, purchaseContext.getCandidates());
        toremove.forEach(purchaseContext::delete);
        List<OpenPosition<C>> purchase = getNewPurchase(context, purchaseContext.getCandidates());
        for(OpenPosition<C> p : purchase){

        }

    }



}
