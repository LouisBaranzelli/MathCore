package org.fin.loading;

import org.fin.context.DataContextException;
import org.fin.context.FullDataContext;
import org.fin.instruments.Stock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link VectorDataLoader} : le vecteur fourni doit ressortir intact du contexte, après alignement et grille.
 * Fin : samedi 25/02/2023 à 0 h UTC, quand la bougie du vendredi 24 se clôture ; 10 jours ouvrés remontent au lundi 13/02.
 * Imputation LOCF avec 0 % de valeurs manquantes tolérées : toute date de grille non fournie ferait échouer le chargement.
 */
@DisplayName("Loader de vecteurs choisis")
class VectorDataLoaderTest {

    private static final Vector CLOSES = new ArrayVector(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);

    private long end;
    private VectorDataLoader loader;

    @BeforeEach
    void setUp() {
        end = TimeTools.fromDateTimeStringToLong("2023-02-25T00:00:00", ZoneIdEnum.UTC);
        loader = new VectorDataLoader().put(Stock.AI, TimeFrame.D, CLOSES);
    }

    /** Deux week-ends sont sautés : le 10e jour ouvré avant le 24 inclus est le lundi 13. */
    @Test
    @DisplayName("Le début calculé contient exactement n jours ouvrés")
    void startForShouldSkipWeekends() {
        long start = VectorDataLoader.startFor(Stock.AI, TimeFrame.D, end, 10);

        assertEquals(TimeTools.fromDateTimeStringToLong("2023-02-13T00:00:00", ZoneIdEnum.EUROPE_PARIS), start);
        assertEquals(10, VectorDataLoader.validDates(Stock.AI, TimeFrame.D, start, end).size());
    }

    @Test
    @DisplayName("Le contexte restitue exactement le vecteur chargé")
    void contextShouldReturnLoadedVector() throws DataContextException {
        long start = VectorDataLoader.startFor(Stock.AI, TimeFrame.D, end, 10);
        FullDataContext context = new FullDataContext(start, end, new LastObservationCarriedForwardStrategy(1L, 0.0), List.of(loader),
                List.of(Stock.AI), List.of(TimeFrame.D));

        Vector loaded = context.getCandleTimeSerie(Stock.AI, TimeFrame.D).getCloseTimeSerie().toVector();

        assertTrue(CLOSES.equals(loaded));
    }

    @Test
    @DisplayName("Refuse un vecteur dont la taille ne correspond pas aux dates valides")
    void shouldRejectSizeMismatch() {
        long start = VectorDataLoader.startFor(Stock.AI, TimeFrame.D, end, 9);

        assertThrows(LoadingException.class, () -> loader.load(start, end, Stock.AI, TimeFrame.D));
    }

    @Test
    @DisplayName("Refuse un instrument sans vecteur enregistré")
    void shouldRejectUnknownInstrument() {
        assertThrows(LoadingException.class, () -> loader.load(0L, end, Stock.TTE, TimeFrame.D));
    }
}
