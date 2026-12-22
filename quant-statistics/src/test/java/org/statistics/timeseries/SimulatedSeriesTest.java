package org.statistics.timeseries;

import org.math.vector.Vector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.statistics.descriptive.DescriptiveStatistics;
import org.statistics.hypothesis.unitroot.AugmentedDickeyFullerTest;
import org.statistics.hypothesis.unitroot.DeterministicTerms;
import org.statistics.hypothesis.unitroot.EngleGrangerResult;
import org.statistics.hypothesis.unitroot.EngleGrangerTest;

import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link SimulatedSeries} : reproductibilité, propriétés de loi sur de grands échantillons
 * (tolérances de quelques erreurs-types, graine fixe donc résultat déterministe) et rejet des paramètres invalides.
 * Zone non couverte : normalité des innovations (déléguée à {@link RandomGenerator#nextGaussian()}).
 */
@DisplayName("Simulation de séries temporelles")
class SimulatedSeriesTest {

    private static final long SEED = 42L;
    private static final int LARGE = 20_000;

    private static RandomGenerator random() {
        return RandomGeneratorFactory.of("L64X128MixRandom").create(SEED);
    }

    @Test
    @DisplayName("Une même graine donne la même série")
    void sameSeedShouldGiveSameSeries() {
        Vector first = SimulatedSeries.randomWalk(100, 50.0, 1.0, random());
        Vector second = SimulatedSeries.randomWalk(100, 50.0, 1.0, random());

        assertTrue(first.equals(second));
    }

    @Test
    @DisplayName("La marche aléatoire part de sa valeur initiale")
    void randomWalkShouldStartAtStart() {
        Vector walk = SimulatedSeries.randomWalk(10, 50.0, 1.0, random());

        assertEquals(10, walk.size());
        assertEquals(50.0, walk.getValue(0), 0.0);
    }

    /** Var(Δx) = σ² ; erreur-type relative ≈ √(2/n) ≈ 1 % pour n = 20 000. */
    @Test
    @DisplayName("Les accroissements de la marche aléatoire ont la variance σ²")
    void randomWalkIncrementsShouldHaveVarianceSigmaSquared() {
        Vector walk = SimulatedSeries.randomWalk(LARGE, 0.0, 2.0, random());

        assertEquals(4.0, DescriptiveStatistics.variance(LaggedDesign.difference(walk)), 0.2);
    }

    /** Variance stationnaire σ² / (1 − φ²) = 1 / 0,75 ≈ 1,333 pour φ = 0,5, σ = 1. */
    @Test
    @DisplayName("L'AR(1) a la variance stationnaire σ² / (1 − φ²)")
    void ar1ShouldHaveStationaryVariance() {
        Vector noise = SimulatedSeries.ar1(LARGE, 0.5, 1.0, random());

        assertEquals(1.0 / 0.75, DescriptiveStatistics.variance(noise), 0.07);
    }

    /** ADF sans constante ni retard : γ̂ estime φ − 1. */
    @Test
    @DisplayName("L'ADF retrouve φ sur un AR(1)")
    void adfShouldRecoverPhi() {
        Vector noise = SimulatedSeries.ar1(LARGE, 0.8, 1.0, random());

        double gamma = new AugmentedDickeyFullerTest().test(noise, DeterministicTerms.NONE, 0, 1).gamma();

        assertEquals(0.8 - 1, gamma, 0.02);
    }

    /** 1 000 points : Engle-Granger retrouve β et rejette la racine unitaire. */
    @Test
    @DisplayName("La série cointégrée est détectée avec le bon β")
    void cointegratedShouldBeDetectedWithTrueBeta() {
        RandomGenerator random = random();
        Vector x = SimulatedSeries.randomWalk(1_000, 50.0, 1.0, random);
        Vector y = SimulatedSeries.cointegrated(x, 10.0, 1.5, 0.5, 1.0, random);

        EngleGrangerResult result = new EngleGrangerTest().test(y, x, 1);

        assertTrue(result.isCointegrated(0.01));
        assertEquals(1.5, result.beta(), 0.05);
    }

    @Test
    @DisplayName("Deux marches aléatoires indépendantes ne sont pas cointégrées")
    void independentWalksShouldNotBeCointegrated() {
        RandomGenerator random = random();
        Vector x = SimulatedSeries.randomWalk(1_000, 50.0, 1.0, random);
        Vector y = SimulatedSeries.randomWalk(1_000, 80.0, 1.0, random);

        assertTrue(!new EngleGrangerTest().test(y, x, 1).isCointegrated(0.05));
    }

    @ParameterizedTest(name = "phi = {0}")
    @ValueSource(doubles = {1.0, -1.0, 1.5, Double.NaN})
    @DisplayName("Rejette un AR(1) non stationnaire")
    void ar1ShouldRejectNonStationaryPhi(double phi) {
        RandomGenerator random = random();

        assertThrows(IllegalArgumentException.class, () -> SimulatedSeries.ar1(10, phi, 1.0, random));
    }

    @ParameterizedTest(name = "sigma = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un σ non strictement positif et fini")
    void shouldRejectInvalidSigma(double sigma) {
        RandomGenerator random = random();

        assertThrows(IllegalArgumentException.class, () -> SimulatedSeries.randomWalk(10, 0.0, sigma, random));
    }

    @ParameterizedTest(name = "n = {0}")
    @ValueSource(ints = {0, -1})
    @DisplayName("Rejette une taille non positive")
    void shouldRejectNonPositiveSize(int n) {
        RandomGenerator random = random();

        assertThrows(IllegalArgumentException.class, () -> SimulatedSeries.randomWalk(n, 0.0, 1.0, random));
    }

    @Test
    @DisplayName("Rejette un générateur nul")
    void shouldRejectNullRandom() {
        assertThrows(NullPointerException.class, () -> SimulatedSeries.ar1(10, 0.5, 1.0, null));
    }

    @Test
    @DisplayName("Rejette une série x nulle")
    void cointegratedShouldRejectNullX() {
        RandomGenerator random = random();

        assertThrows(NullPointerException.class, () -> SimulatedSeries.cointegrated(null, 0.0, 1.0, 0.5, 1.0, random));
    }
}
