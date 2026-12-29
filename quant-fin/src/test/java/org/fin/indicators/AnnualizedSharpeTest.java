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
}
