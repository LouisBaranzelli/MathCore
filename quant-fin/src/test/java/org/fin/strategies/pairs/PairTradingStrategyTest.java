package org.fin.strategies.pairs;

import org.fin.candles.CandleTimeSerie;
import org.fin.context.DataContext;
import org.fin.instruments.Indicator;
import org.fin.instruments.Instrument;
import org.fin.strategies.Side;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.series.timeserie.TimeFrame;
import org.statistics.modelselection.InformationCriterion;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests de construction de {@link PairTradingStrategy}.
 * Zone non couverte : {@code screen} (demande un DataContext de bougies synthétiques).
 */
@DisplayName("Stratégie de pairs trading")
class PairTradingStrategyTest {

    private static final List<Instrument> UNIVERSE = List.of(Indicator.VIX, Indicator.DXY);


    @Test
    @DisplayName("Accepte les paramètres par défaut")
    void shouldBuildWithDefaults() {
        assertDoesNotThrow(() -> new PairTradingStrategy(UNIVERSE));
    }

    @ParameterizedTest(name = "significance = {0}")
    @ValueSource(doubles = {0.0, 1.0, -0.05, Double.NaN})
    @DisplayName("Rejette un seuil hors de ]0, 1[")
    void shouldRejectInvalidSignificance(double significance) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(UNIVERSE, significance, InformationCriterion.BIC, 2.0, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    @Test
    @DisplayName("Rejette un critère de retards nul")
    void shouldRejectNullCriterion() {
        assertThrows(NullPointerException.class, () -> new PairTradingStrategy(UNIVERSE, 0.05, null, 2.0, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    @ParameterizedTest(name = "controlShare = {0}")
    @ValueSource(doubles = {0.0, 1.0, -0.1, Double.NaN})
    @DisplayName("Rejette une part de contrôle hors de ]0, 1[")
    void shouldRejectInvalidControlShare(double controlShare) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(UNIVERSE, 0.05, InformationCriterion.BIC, 2.0, 20.0, controlShare, new PairReliability(), new PairValidity()));
    }

    @Test
    @DisplayName("Rejette une fiabilité nulle")
    void shouldRejectNullPairReliability() {
        assertThrows(NullPointerException.class,
                () -> new PairTradingStrategy(UNIVERSE, 0.05, InformationCriterion.BIC, 2.0, 20.0, 0.30, null, new PairValidity()));
    }

    @ParameterizedTest(name = "entryZScore = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un z d'entrée nul, négatif ou non fini")
    void shouldRejectInvalidEntryZScore(double entryZScore) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(UNIVERSE, 0.05, InformationCriterion.BIC, entryZScore, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    @ParameterizedTest(name = "minHalfLivesInSample = {0}")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    @DisplayName("Rejette un nombre minimal de demi-vies nul, négatif ou non fini")
    void shouldRejectInvalidMinHalfLives(double minHalfLivesInSample) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(UNIVERSE, 0.05, InformationCriterion.BIC, 2.0, minHalfLivesInSample, 0.30, new PairReliability(), new PairValidity()));
    }

    @Test
    @DisplayName("Rejette des règles de validité nulles")
    void shouldRejectNullPairValidity() {
        assertThrows(NullPointerException.class,
                () -> new PairTradingStrategy(UNIVERSE, 0.05, InformationCriterion.BIC, 2.0, 20.0, 0.30, new PairReliability(), null));
    }

    @ParameterizedTest(name = "entrée = {0}")
    @ValueSource(doubles = {4.0, 5.0})
    @DisplayName("Rejette un seuil d'entrée qui n'est pas sous zStop")
    void shouldRejectEntryNotBelowZStop(double entryZScore) {
        assertThrows(IllegalArgumentException.class,
                () -> new PairTradingStrategy(UNIVERSE, 0.05, InformationCriterion.BIC, entryZScore, 20.0, 0.30, new PairReliability(), new PairValidity()));
    }

    /** Entrée 2, zStop 4 : 0 sous 2, linéaire de 0 à 1 entre 2 et 4, 0 dès 4 (rupture). Symétrique en z. */
    @ParameterizedTest(name = "z = {0} -> {1}")
    @CsvSource({"0.0, 0.0", "0.5, 0.0", "1.99, 0.0", "2.0, 0.0", "3.0, 0.5", "-3.0, 0.5", "3.5, 0.75", "-2.5, 0.25",
            "3.999, 0.9995", "4.0, 0.0", "-6.0, 0.0"})
    @DisplayName("Calcule la force d'entrée à partir du z-score")
    void strengthShouldScaleBetweenEntryAndStop(double z, double expected) {
        assertEquals(expected, PairTradingStrategy.strength(z, 2.0, 4.0), 1e-12);
    }

    /**
     * Jambe hedge : z &gt; 0 → short spread → +β hedge ; z &lt; 0 → long spread → −β hedge.
     * Avec β &lt; 0, le sens s'inverse (long spread = long des deux jambes).
     */
    @ParameterizedTest(name = "z = {0}, β = {1} -> {2}")
    @CsvSource({"2.5, 1.5, LONG", "-2.5, 1.5, SHORT", "2.5, -0.8, SHORT", "-2.5, -0.8, LONG"})
    @DisplayName("Déduit le sens de la jambe hedge du signe de β·z")
    void hedgeSideShouldFollowSignOfBetaTimesZ(double z, double beta, Side expected) {
        assertEquals(expected, PairTradingStrategy.hedgeSide(z, beta));
    }

    @ParameterizedTest(name = "z = {0}, β = {1}")
    @CsvSource({"0.0, 1.5", "2.5, 0.0"})
    @DisplayName("Refuse de choisir un sens quand β·z = 0")
    void hedgeSideShouldRejectZeroDirection(double z, double beta) {
        assertThrows(IllegalStateException.class, () -> PairTradingStrategy.hedgeSide(z, beta));
    }

    /** Inverse de hedgeSide : hedge LONG avec β &gt; 0 ⇔ entrée sur z &gt; 0. */
    @ParameterizedTest(name = "hedge {0}, β = {1} -> signe {2}")
    @CsvSource({"LONG, 1.5, 1.0", "SHORT, 1.5, -1.0", "LONG, -0.8, -1.0", "SHORT, -0.8, 1.0"})
    @DisplayName("Retrouve le côté du z d'entrée à partir du sens du hedge et de β")
    void entrySignShouldInvertHedgeSide(Side side, double beta, double expected) {
        assertEquals(expected, PairTradingStrategy.entrySign(side, beta), 0.0);
    }

    /** Entrée à 2 : nulle tant que le spread reste au-delà, 1 dès l'équilibre atteint ou dépassé. */
    @ParameterizedTest(name = "u = {0} -> {1}")
    @CsvSource({"3.0, 0.0", "2.0, 0.0", "1.5, 0.25", "1.0, 0.5", "0.5, 0.75", "0.0, 1.0", "-0.7, 1.0"})
    @DisplayName("Fait monter la pression de sortie quand le spread revient vers 0")
    void sellPressureShouldRiseTowardEquilibrium(double zOnEntrySide, double expected) {
        assertEquals(expected, PairTradingStrategy.sellPressure(zOnEntrySide, 2.0), 1e-12);
    }

    /** Les doublons sont retirés avant de compter. */
    @Test
    @DisplayName("Rejette un univers de moins de deux instruments distincts")
    void shouldRejectTooSmallUniverse() {
        assertThrows(IllegalArgumentException.class, () -> new PairTradingStrategy(List.of(Indicator.VIX, Indicator.VIX)));
    }

    @Test
    @DisplayName("Rejette un univers nul")
    void shouldRejectNullUniverse() {
        assertThrows(NullPointerException.class, () -> new PairTradingStrategy(null));
    }

    @Test
    @DisplayName("Garde l'univers sans doublon")
    void shouldKeepDistinctUniverse() {
        PairTradingStrategy strategy = new PairTradingStrategy(List.of(Indicator.VIX, Indicator.DXY, Indicator.VIX));

        assertEquals(List.of(Indicator.VIX, Indicator.DXY), strategy.universe());
    }

    /** Le contexte ne contient que VIX : DXY, membre de l'univers, manque. */
    @Test
    @DisplayName("Rejette un contexte auquel manque un instrument de l'univers")
    void screenShouldRejectContextMissingUniverseInstrument() {
        PairTradingStrategy strategy = new PairTradingStrategy(UNIVERSE);

        assertThrows(IllegalArgumentException.class, () -> strategy.screen(new InstrumentsOnlyContext(Set.of(Indicator.VIX))));
    }

    /** Contexte réduit à sa liste d'instruments. */
    private record InstrumentsOnlyContext(Set<Instrument> instruments) implements DataContext {
        @Override
        public CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long getCurrentTimestamp() {
            return 0L;
        }

        @Override
        public Set<Instrument> getInstruments() {
            return instruments;
        }

        @Override
        public double getPercentLoaded() {
            return 1.0;
        }

        @Override
        public TimeFrame[] getTimeFrames() {
            return new TimeFrame[0];
        }

        @Override
        public long getStart() {
            return 0L;
        }

        @Override
        public long getEnd() {
            return 1L;
        }
    }
}
