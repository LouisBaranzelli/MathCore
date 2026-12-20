package org.fin.definitions.history;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * Découpe un {@link DataContext} en périodes d'estimation et de validation à une date de coupure commune.
 * <p>
 * Garantie anti-fuite : une bougie couvre [ouverture, ouverture + durée de l'unité de temps[ ; elle n'est en
 * estimation que si elle est <b>terminée</b> à la coupure, en validation que si elle <b>s'ouvre</b> à la coupure
 * ou après. Une bougie à cheval sur la coupure (ex. la bougie journalière du jour coupé à 14 h) n'appartient
 * à aucune des deux périodes : sa clôture contient de l'information postérieure à la coupure.
 * La coupure effective diffère donc selon l'unité de temps, mais aucune information de validation ne peut
 * se retrouver en estimation.
 * <p>
 * Hypothèse : l'horodatage d'une bougie est son ouverture. La fin est calculée avec la durée nominale de l'unité
 * de temps (prudent : une bougie journalière est considérée terminée à minuit, après la clôture réelle).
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
     * @param outOfSampleShare part finale de la durée réservée à la validation, dans ]0, 1[
     */
    public static TemporalSplit split(DataContext context, double outOfSampleShare) {
        Objects.requireNonNull(context, "context must not be null");
        if (!(outOfSampleShare > 0 && outOfSampleShare < 1)) {
            log.error("{} invalidArgument reason=shareOutOfRange outOfSampleShare={}", LOG_TAG, outOfSampleShare);
            throw new IllegalArgumentException("outOfSampleShare must be in ]0, 1[");
        }
        long span = context.getEnd() - context.getStart();
        return split(context, context.getStart() + Math.round(span * (1.0 - outOfSampleShare)));
    }
}
