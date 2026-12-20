package org.fin.definitions.history;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * Découpe un {@link DataContext} en périodes d'estimation et de test à une date de coupure commune.
 * <p>
 * Garantie anti-fuite : une bougie n'est en estimation que si sa période est <b>terminée</b> à la coupure,
 * en test que si sa période <b>commence</b> à la coupure ou après. Une bougie à cheval sur la coupure
 * (ex. la bougie journalière du jour coupé à 14 h, la bougie hebdomadaire d'une semaine coupée le mercredi)
 * n'appartient à aucune des deux périodes : elle mélange de l'information d'avant et d'après la coupure.
 * La coupure effective diffère donc selon l'unité de temps, mais aucune information de test ne peut
 * se retrouver en estimation.
 * <p>
 * La période est déduite de l'unité de temps, pas de l'horodatage (une bougie hebdomadaire est datée du vendredi) :
 * voir {@link CandlePeriod}. Prudent : une bougie journalière est considérée terminée à minuit, après la clôture réelle.
 */
public final class DataContextSplitter {

    private static final Logger log = LoggerFactory.getLogger(DataContextSplitter.class);
    private static final String LOG_TAG = "[DATA CONTEXT SPLITTER]";

    private DataContextSplitter() {
    }

    /**
     * @param context source, non nul
     * @param splitAt date de coupure, même horloge que le contexte (epoch secondes, {@link org.series.TimeTools}), strictement entre le début et la fin du contexte
     */
    public static TemporalSplit split(DataContext context, long splitAt) {
        Objects.requireNonNull(context, "context must not be null");
        log.trace("{} splitStart start={} end={} splitAt={}", LOG_TAG, context.getStart(), context.getEnd(), splitAt);
        if (!(splitAt > context.getStart() && splitAt < context.getEnd())) {
            log.error("{} invalidArgument reason=splitOutsideContext start={} end={} splitAt={}",
                    LOG_TAG, context.getStart(), context.getEnd(), splitAt);
            throw new IllegalArgumentException("splitAt must be strictly between context start and end");
        }
        TemporalSplit split = new TemporalSplit(
                new BoundedDataContext(context, context.getStart(), splitAt, BoundedDataContext.Side.BEFORE),
                new BoundedDataContext(context, splitAt, context.getEnd(), BoundedDataContext.Side.AFTER),
                splitAt);
        log.debug("{} splitCompleted splitAt={}", LOG_TAG, splitAt);
        return split;
    }

    /**
     * Coupure à une fraction de la durée du contexte.
     *
     * @param context          source, non nul
     * @param testShare part finale de la durée réservée au test, dans ]0, 1[
     */
    public static TemporalSplit split(DataContext context, double testShare) {
        Objects.requireNonNull(context, "context must not be null");
        if (!(testShare > 0 && testShare < 1)) {
            log.error("{} invalidArgument reason=shareOutOfRange testShare={}", LOG_TAG, testShare);
            throw new IllegalArgumentException("testShare must be in ]0, 1[");
        }
        long span = context.getEnd() - context.getStart();
        return split(context, context.getStart() + Math.round(span * (1.0 - testShare)));
    }
}
