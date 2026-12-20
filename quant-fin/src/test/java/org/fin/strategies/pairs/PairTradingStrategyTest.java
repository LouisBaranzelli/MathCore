package org.fin.strategies.pairs;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.statistics.modelselection.InformationCriterion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests de construction de {@link PairTradingStrategy}.
 * Zone non couverte : {@code screen} (demande un DataContext de bougies synthétiques).
 */
@DisplayName("Stratégie de pairs trading")
class PairTradingStrategyTest {

    @Test
    @DisplayName("Accepte les paramètres par défaut")
    void shouldBuildWithDefaults() {
        assertDoesNotThrow(() -> new PairTradingStrategy());
    }

    @ParameterizedTest(name = "significance = {0}")
    @ValueSource(doubles = {0.0, 1.0, -0.05, Double.NaN})
    @DisplayName("Rejette un seuil hors de ]0, 1[")
    void shouldRejectInvalidSignificance(double significance) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(significance, InformationCriterion.BIC, 2.0, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    @Test
    @DisplayName("Rejette un critère de retards nul")
    void shouldRejectNullCriterion() {
        assertThrows(NullPointerException.class, () -> new PairTradingStrategy(0.05, null, 2.0, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    @ParameterizedTest(name = "controlShare = {0}")
    @ValueSource(doubles = {0.0, 1.0, -0.1, Double.NaN})
    @DisplayName("Rejette une part de contrôle hors de ]0, 1[")
    void shouldRejectInvalidControlShare(double controlShare) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(0.05, InformationCriterion.BIC, 2.0, 20.0, controlShare, new PairReliability(), new PairValidity()));
    }

    @Test
    @DisplayName("Rejette une fiabilité nulle")
    void shouldRejectNullPairReliability() {
        assertThrows(NullPointerException.class,
                () -> new PairTradingStrategy(0.05, InformationCriterion.BIC, 2.0, 20.0, 0.30, null, new PairValidity()));
    }

    @ParameterizedTest(name = "entryZScore = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un z d'entrée nul, négatif ou non fini")
    void shouldRejectInvalidEntryZScore(double entryZScore) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(0.05, InformationCriterion.BIC, entryZScore, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    @ParameterizedTest(name = "minHalfLivesInSample = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un nombre minimal de demi-vies nul, négatif ou non fini")
    void shouldRejectInvalidMinHalfLives(double minHalfLivesInSample) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(0.05, InformationCriterion.BIC, 2.0, minHalfLivesInSample, 0.30, new PairReliability(), new PairValidity()));
    }

    @Test
    @DisplayName("Rejette des règles de validité nulles")
    void shouldRejectNullPairValidity() {
        assertThrows(NullPointerException.class,
                () -> new PairTradingStrategy(0.05, InformationCriterion.BIC, 2.0, 20.0, 0.30, new PairReliability(), null));
    }
}
