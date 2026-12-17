package org.statistics.frequentist.modelselection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.math.matrix.DenseMatrix;
import org.math.vector.ArrayVector;
import org.statistics.frequentist.estimator.parametric.model.linear.MultipleLinearLeastSquaresEstimator;
import org.statistics.frequentist.estimator.parametric.model.linear.MultipleLinearRegressionResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link InformationCriterion} et de la log-vraisemblance gaussienne d'une régression OLS.
 * <p>
 * Référence : statsmodels 0.15 {@code OLS(y, X).fit()} → {@code ssr}, {@code llf}, {@code aic}, {@code bic},
 * où k = nombre de coefficients (σ² non compté).
 */
@DisplayName("Critères d'information AIC et BIC")
class InformationCriterionTest {

    private static final double EPSILON = 1e-9;

    private static final double REFERENCE_SSR = 0.070111063648;
    private static final double REFERENCE_LOG_LIKELIHOOD = 7.596956584070;
    private static final double REFERENCE_AIC = -9.193913168140;
    private static final double REFERENCE_BIC = -8.955588543101;

    private MultipleLinearRegressionResult regression;

    /** Régression y ~ 1 + x1 + x2 sur 8 points : n = 8, k = 3. */
    @BeforeEach
    void setUp() {
        double[][] x = {
                {1, 1.0, 2.0}, {1, 2.0, 1.0}, {1, 3.0, 4.0}, {1, 4.0, 3.0},
                {1, 5.0, 6.0}, {1, 6.0, 5.5}, {1, 7.0, 8.0}, {1, 8.0, 7.0}
        };
        double[] y = {3.1, 3.9, 7.2, 7.8, 11.1, 11.9, 15.2, 15.8};
        regression = new MultipleLinearLeastSquaresEstimator().fit(new DenseMatrix(x), new ArrayVector(y));
    }

    @Nested
    @DisplayName("Valeurs de référence")
    class ReferenceTest {

        @Test
        @DisplayName("Calcule la somme des carrés des résidus")
        void shouldComputeSsr() {
            assertEquals(REFERENCE_SSR, regression.sumOfSquaredResiduals(), EPSILON);
        }

        @Test
        @DisplayName("Calcule la log-vraisemblance gaussienne de la régression")
        void shouldComputeLogLikelihood() {
            assertEquals(REFERENCE_LOG_LIKELIHOOD, regression.logLikelihood(), EPSILON);
        }

        @Test
        @DisplayName("Calcule l'AIC comme statsmodels")
        void shouldComputeAic() {
            double aic = InformationCriterion.AIC.compute(regression.logLikelihood(), 3, 8);

            assertEquals(REFERENCE_AIC, aic, EPSILON);
        }

        @Test
        @DisplayName("Calcule le BIC comme statsmodels")
        void shouldComputeBic() {
            double bic = InformationCriterion.BIC.compute(regression.logLikelihood(), 3, 8);

            assertEquals(REFERENCE_BIC, bic, EPSILON);
        }
    }

    @Nested
    @DisplayName("Pénalité")
    class PenaltyTest {

        /** À ajustement égal, un paramètre de plus coûte 2 en AIC. */
        @Test
        @DisplayName("L'AIC augmente de 2 par paramètre")
        void aicPenaltyShouldBeTwoPerParameter() {
            double difference = InformationCriterion.AIC.compute(-10.0, 4, 100) - InformationCriterion.AIC.compute(-10.0, 3, 100);

            assertEquals(2.0, difference, EPSILON);
        }

        @Test
        @DisplayName("Le BIC augmente de ln(n) par paramètre")
        void bicPenaltyShouldBeLogNPerParameter() {
            double difference = InformationCriterion.BIC.compute(-10.0, 4, 100) - InformationCriterion.BIC.compute(-10.0, 3, 100);

            assertEquals(Math.log(100), difference, EPSILON);
        }

        /** Dès n ≥ 8 (ln 8 > 2), le BIC pénalise plus que l'AIC : il retient des modèles plus petits. */
        @Test
        @DisplayName("Le BIC pénalise plus que l'AIC dès n ≥ 8")
        void bicShouldPenalizeMoreThanAic() {
            assertTrue(InformationCriterion.BIC.compute(-10.0, 3, 8) > InformationCriterion.AIC.compute(-10.0, 3, 8));
        }

        /** −2·ln L gaussien = n·ln(SSR/n) + constante : seule la différence de SSR compte entre modèles. */
        @Test
        @DisplayName("Entre deux modèles, la différence ne dépend que du rapport des SSR")
        void differenceShouldDependOnSsrRatioOnly() {
            double difference = -2.0 * (InformationCriterion.gaussianLogLikelihood(200.0, 240)
                    - InformationCriterion.gaussianLogLikelihood(264.0, 240));

            assertEquals(240 * Math.log(200.0 / 264.0), difference, EPSILON);
        }
    }

    @Nested
    @DisplayName("Validation des arguments")
    class ValidationTest {

        @ParameterizedTest(name = "{0}")
        @EnumSource(InformationCriterion.class)
        @DisplayName("Rejette une log-vraisemblance non finie")
        void computeShouldRejectNonFiniteLogLikelihood(InformationCriterion criterion) {
            assertThrows(IllegalArgumentException.class, () -> criterion.compute(Double.NaN, 3, 10));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(InformationCriterion.class)
        @DisplayName("Rejette un nombre de paramètres négatif")
        void computeShouldRejectNegativeParameterCount(InformationCriterion criterion) {
            assertThrows(IllegalArgumentException.class, () -> criterion.compute(-10.0, -1, 10));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(InformationCriterion.class)
        @DisplayName("Rejette une taille d'échantillon nulle")
        void computeShouldRejectZeroSampleSize(InformationCriterion criterion) {
            assertThrows(IllegalArgumentException.class, () -> criterion.compute(-10.0, 3, 0));
        }

        @ParameterizedTest(name = "SSR = {0}")
        @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
        @DisplayName("Rejette une SSR nulle, négative ou non finie")
        void gaussianLogLikelihoodShouldRejectInvalidSsr(double ssr) {
            assertThrows(IllegalArgumentException.class, () -> InformationCriterion.gaussianLogLikelihood(ssr, 10));
        }

        @Test
        @DisplayName("Rejette une taille d'échantillon nulle pour la log-vraisemblance")
        void gaussianLogLikelihoodShouldRejectZeroSampleSize() {
            assertThrows(IllegalArgumentException.class, () -> InformationCriterion.gaussianLogLikelihood(1.0, 0));
        }
    }
}
