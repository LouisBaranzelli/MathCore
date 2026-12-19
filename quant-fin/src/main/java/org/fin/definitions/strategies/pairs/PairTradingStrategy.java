package org.fin.definitions.strategies.pairs;

import org.fin.definitions.assets.Instrument;
import org.fin.definitions.assets.InstrumentService;
import org.fin.definitions.history.DataContext;
import org.fin.definitions.strategies.OpenPosition;
import org.fin.definitions.strategies.Opportunity;
import org.fin.definitions.strategies.Strategy;
import org.series.timeserie.DoubleTimeSerie;
import org.series.timeserie.TimeFrame;
import org.statistics.frequentist.hypothesis.unitroot.EngleGrangerResult;
import org.statistics.frequentist.hypothesis.unitroot.EngleGrangerTest;
import org.statistics.frequentist.modelselection.InformationCriterion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PairTradingStrategy implements Strategy<PairTradingCalibration> {

    EngleGrangerTest engleGrangerTest = new EngleGrangerTest();
    int halflifeLimitationSampleSize = 20; // meilleur compromis entre pour eliminer les faux positif (marche aléatoire détecté)

    /*
    HL <= reduit le nombre de Faux positif sans couter en vrai positif
    HL > 20 reduit le nombre de faux positif mais aussi de vrai / positif
    HL > 30 redut tres considerablement le nombre de vrai/positif et de faux positif
    autre alternative augmenter la taille de la serie
     */
    public void PairTradingCalibration(int halflifeLimitation){
        this.halflifeLimitationSampleSize = halflifeLimitation;
    }

    @Override
    public List<Opportunity<PairTradingCalibration>> chase(DataContext context) {

        List<Opportunity<PairTradingCalibration>> opportunities = new ArrayList<>();
        List<Instrument> instruments = context.getInstruments().stream().toList();
        List<InstrumentPair> instrumentPairs = InstrumentService.combine(instruments).stream().map(m -> new InstrumentPair(m.getKey(), m.getValue())).toList();
        for (TimeFrame timeFrame : context.getTimeFrames()){
            for (InstrumentPair instrumentPair : instrumentPairs){
                DoubleTimeSerie dependent = context.getCandleTimeSerie(instrumentPair.dependent(), timeFrame).getCloseTimeSerie();
                DoubleTimeSerie hedge = context.getCandleTimeSerie(instrumentPair.hedge(), timeFrame).getCloseTimeSerie();
                EngleGrangerResult engleGrangerResult = this.engleGrangerTest.test(dependent.toVector(), hedge.toVector(), InformationCriterion.BIC);
                if (engleGrangerResult.isCointegrated(0.05) && sampleHasEnoughHl(engleGrangerResult.adfResult().sampleSize(), halflifeLimitationSampleSize)){
                    PairTradingCalibration calibration = from(engleGrangerResult, instrumentPair, context.getEnd());
                    opportunities.add(new PairOpportunity(calibration, context.getEnd(), timeFrame));
                }
            }
        }
        return Collections.unmodifiableList(opportunities);
    }

    @Override
    public boolean isStillValid(PairTradingCalibration calibration, DataContext history) {
        return false;
    }

    @Override
    public double strength(PairTradingCalibration calibration, DataContext history) {
        return 0;
    }

    @Override
    public double sellPressure(OpenPosition<PairTradingCalibration> position, DataContext history) {
        return 0;
    }

    private boolean sampleHasEnoughHl(int HL, int size){
        return HL / size >= halflifeLimitationSampleSize;
    }

    private PairTradingCalibration from(EngleGrangerResult engleGrangerResult, InstrumentPair instrumentPair, long at){
        return new PairTradingCalibration(
                instrumentPair.dependent(),
                instrumentPair.hedge(),
                engleGrangerResult.alpha(),
                engleGrangerResult.beta(),
                engleGrangerResult.sigma(),
                engleGrangerResult.adfResult().halfLife(),
                at,
                engleGrangerResult.pValue()
                );

    }
}
