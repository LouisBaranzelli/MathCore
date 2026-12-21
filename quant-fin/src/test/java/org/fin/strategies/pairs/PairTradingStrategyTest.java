package org.fin.strategies.pairs;

import org.fin.strategies.Side;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.statistics.modelselection.InformationCriterion;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @ParameterizedTest(name = "entrée = {0}")
    @ValueSource(doubles = {4.0, 5.0})
    @DisplayName("Rejette un seuil d'entrée qui n'est pas sous zStop")
    void shouldRejectEntryNotBelowZStop(double entryZScore) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(0.05, InformationCriterion.BIC, entryZScore, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    /** Entrée 2, zStop 4 : 0 sous 2, linéaire de 0 à 1 entre 2 et 4, 0 dès 4 (rupture). Symétrique en z. */
    @ParameterizedTest(name = "z = {0} -> {1}")
    @CsvSource({"0.0, 0.0", "0.5, 0.0", "1.99, 0.0", "2.0, 0.0", "3.0, 0.5", "-3.0, 0.5", "3.5, 0.75", "-2.5, 0.25",
            "3.999, 0.9995", "4.0, 0.0", "-6.0, 0.0"})
    @DisplayName("Calcule la force d'entrée à partir du z-score")
    void strengthShouldScaleBetweenEntryAndStop(double z, double expected) {
        assertEquals(expected, PairTradingStrategy.strength(z, 2.0, 4.0), 1e-12);
    }

    /** On parie sur le retour vers 0 : spread trop bas → LONG spread, trop haut → SHORT spread. */
    @ParameterizedTest(name = "z = {0} -> {1}")
    @CsvSource({"-2.5, LONG", "2.5, SHORT", "-0.1, LONG"})
    @DisplayName("Déduit le sens du spread du signe de z")
    void directionShouldFollowSignOfZ(double z, Side expected) {
        assertEquals(expected, PairTradingStrategy.direction(z));
    }

    @ParameterizedTest(name = "z = {0}")
    @ValueSource(doubles = {0.0, Double.NaN})
    @DisplayName("Refuse de choisir un sens quand z = 0 ou n'est pas défini")
    void directionShouldRejectUndefinedZ(double z) {
        assertThrows(IllegalStateException.class, () -> PairTradingStrategy.direction(z));
    }

    /** LONG spread est entré sur z &lt; 0 : compter z du côté de l'entrée revient à le changer de signe. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"LONG, -1.0", "SHORT, 1.0"})
    @DisplayName("Retrouve le signe du z d'entrée à partir du sens de la position")
    void entrySignShouldFollowDirection(Side direction, double expected) {
        assertEquals(expected, PairTradingStrategy.entrySign(direction), 0.0);
    }

    /** Entrée à 2 : nulle tant que le spread reste au-delà, 1 dès l'équilibre atteint ou dépassé. */
    @ParameterizedTest(name = "u = {0} -> {1}")
    @CsvSource({"3.0, 0.0", "2.0, 0.0", "1.5, 0.25", "1.0, 0.5", "0.5, 0.75", "0.0, 1.0", "-0.7, 1.0"})
    @DisplayName("Fait monter la pression de sortie quand le spread revient vers 0")
    void sellPressureShouldRiseTowardEquilibrium(double zOnEntrySide, double expected) {
        assertEquals(expected, PairTradingStrategy.sellPressure(zOnEntrySide, 2.0), 1e-12);
    }
}
