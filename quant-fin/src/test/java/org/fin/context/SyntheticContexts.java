package org.fin.context;

import org.fin.instruments.Instrument;
import org.fin.loading.VectorDataLoader;
import org.math.vector.Vector;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;
import org.statistics.timeseries.SimulatedSeries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * Contextes journaliers synthétiques pour tester des stratégies sur des séries de loi connue, en passant par le vrai
 * chargement ({@link VectorDataLoader}, grille, alignement). Toutes les séries finissent à {@link #END}.
 * Imputation interdite (LOCF à 0 % de manquants) : le contexte contient exactement les vecteurs fournis.
 */
public final class SyntheticContexts {

    /** Fin commune des contextes : samedi 28/12/2024 à 0 h UTC, quand la bougie du vendredi 27 se clôture. */
    public static final long END = TimeTools.fromDateTimeStringToLong("2024-12-28T00:00:00", ZoneIdEnum.UTC);
    /** Point de départ des marches aléatoires, assez loin de 0 pour garder des prix positifs. */
    public static final double START_PRICE = 100.0;

    private SyntheticContexts() {
    }

    /** Générateur reproductible. */
    public static RandomGenerator random(long seed) {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
    }

    /** Contexte journalier servant exactement {@code closes} ; toutes les séries ont la même taille. */
    public static FullDataContext of(Map<Instrument, Vector> closes) {
        int size = closes.values().iterator().next().size();
        VectorDataLoader loader = new VectorDataLoader();
        closes.forEach((instrument, values) -> loader.put(instrument, TimeFrame.D, values));
        Instrument first = closes.keySet().iterator().next();
        long start = VectorDataLoader.startFor(first, TimeFrame.D, END, size);
        try {
            return new FullDataContext(start, END, new LastObservationCarriedForwardStrategy(1L, 0.0), List.of(loader),
                    new ArrayList<>(closes.keySet()), List.of(TimeFrame.D));
        } catch (DataContextException e) {
            throw new IllegalStateException("synthetic data must be complete", e);
        }
    }

    /** x marche aléatoire ; y = α + β·x + u, u AR(1) de paramètres φ, σ = 1. */
    public static FullDataContext cointegrated(Instrument y, Instrument x, int n, double alpha, double beta, double phi, long seed) {
        RandomGenerator random = random(seed);
        Vector xs = SimulatedSeries.randomWalk(n, START_PRICE, 1.0, random);
        Vector ys = SimulatedSeries.cointegrated(xs, alpha, beta, phi, 1.0, random);
        Map<Instrument, Vector> closes = new LinkedHashMap<>();
        closes.put(y, ys);
        closes.put(x, xs);
        return of(closes);
    }

    /** Deux marches aléatoires indépendantes. */
    public static FullDataContext independent(Instrument a, Instrument b, int n, long seed) {
        RandomGenerator random = random(seed);
        Map<Instrument, Vector> closes = new LinkedHashMap<>();
        closes.put(a, SimulatedSeries.randomWalk(n, START_PRICE, 1.0, random));
        closes.put(b, SimulatedSeries.randomWalk(n, START_PRICE, 1.0, random));
        return of(closes);
    }

    /** Univers mixte : (y, x) cointégrée comme {@link #cointegrated}, z marche aléatoire indépendante des deux. */
    public static FullDataContext mixed(Instrument y, Instrument x, Instrument z, int n, double alpha, double beta, double phi, long seed) {
        RandomGenerator random = random(seed);
        Vector xs = SimulatedSeries.randomWalk(n, START_PRICE, 1.0, random);
        Map<Instrument, Vector> closes = new LinkedHashMap<>();
        closes.put(y, SimulatedSeries.cointegrated(xs, alpha, beta, phi, 1.0, random));
        closes.put(x, xs);
        closes.put(z, SimulatedSeries.randomWalk(n, START_PRICE, 1.0, random));
        return of(closes);
    }
}
