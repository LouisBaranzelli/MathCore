package org.fin.indicators;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.timegrid.IrregularTimeGrid;
import org.series.timegrid.TimeGrid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests de {@link AnnualizedSharpe} sur une grille d'une date par jour, donc 365,25 rendements par an. */
@DisplayName("Sharpe annualisé")
class AnnualizedSharpeTest {

    private static final long DAY = 86_400L;
    private static final TimeGrid GRID = new IrregularTimeGrid(new long[]{0, DAY, 2 * DAY, 3 * DAY});

    /** Moyenne 2, écart-type 1. */
    @Test
    @DisplayName("Multiplie moyenne / écart-type par la racine du nombre de rendements par an")
    void shouldAnnualize() {
        assertEquals(2 * Math.sqrt(365.25), AnnualizedSharpe.of(new ArrayVector(new double[]{1, 2, 3}), GRID), 1e-9);
    }

    @Test
    @DisplayName("Ne dépend pas du montant investi")
    void shouldNotDependOnScale() {
        Vector returns = new ArrayVector(new double[]{0.01, -0.02, 0.03});

        assertEquals(AnnualizedSharpe.of(returns, GRID), AnnualizedSharpe.of(returns.multiply(1000), GRID), 1e-9);
    }

    @Test
    @DisplayName("N'est pas défini à variance nulle")
    void shouldBeUndefinedWithoutVariance() {
        assertTrue(Double.isNaN(AnnualizedSharpe.of(new ArrayVector(new double[]{1, 1, 1}), GRID)));
    }

    @Test
    @DisplayName("Refuse une série qui ne correspond pas à la grille ou trop courte")
    void shouldRejectInconsistentSizes() {
        assertThrows(IllegalArgumentException.class, () -> AnnualizedSharpe.of(new ArrayVector(new double[]{1, 2}), GRID));
        assertThrows(IllegalArgumentException.class,
                () -> AnnualizedSharpe.of(new ArrayVector(new double[]{1}), new IrregularTimeGrid(new long[]{0, DAY})));
    }

    /** 3 rendements en 3 jours : 1 / années = 365,25 / 3 = 121,75, plus 6² / (2 × 3) = 6. */
    @Test
    @DisplayName("L'erreur standard dépend de la durée et du Sharpe")
    void shouldComputeStandardError() {
        assertEquals(Math.sqrt(121.75), AnnualizedSharpe.standardError(0, GRID), 1e-9);
        assertEquals(Math.sqrt(127.75), AnnualizedSharpe.standardError(-6, GRID), 1e-9);
    }

    @Test
    @DisplayName("L'erreur standard d'un Sharpe non défini ne l'est pas non plus")
    void shouldPropagateUndefinedSharpe() {
        assertTrue(Double.isNaN(AnnualizedSharpe.standardError(Double.NaN, GRID)));
    }

    @Test
    @DisplayName("L'erreur standard refuse une grille de moins de deux rendements")
    void shouldRejectShortGrid() {
        assertThrows(IllegalArgumentException.class, () -> AnnualizedSharpe.standardError(1, new IrregularTimeGrid(new long[]{0, DAY})));
    }
}
