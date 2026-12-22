package org.fin.context;

import org.fin.instruments.Stock;
import org.fin.loading.DummyDataLoader;
import org.fin.loading.LoadingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.StubImputationStrategy;
import org.series.timeserie.TimeFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests de {@link DataContext#getSize} sur un contexte complet et sur ses vues (tranche, découpage).
 * Contexte : du 20/02/2023 au 24/02/2023 (Paris), deux actions, bougies journalières et horaires du DummyDataLoader.
 * Non couvert : contexte sans instrument, FullDataContext ne permettant pas d'en construire un simplement.
 */
@DisplayName("Taille d'un contexte par unité de temps")
class DataContextTest {

    private FullDataContext context;

    @BeforeEach
    void setUp() throws LoadingException {
        long start = TimeTools.fromDateTimeStringToLong("2023-02-20T00:00:00", ZoneIdEnum.EUROPE_PARIS);
        long end = TimeTools.fromDateTimeStringToLong("2023-02-24T00:00:00", ZoneIdEnum.EUROPE_PARIS);
        context = new FullDataContext(start, end, new StubImputationStrategy(), List.of(new DummyDataLoader()),
                List.of(Stock.AI, Stock.TTE), List.of(TimeFrame.D, TimeFrame.HR));
    }

    /** Séries alignées : la taille du contexte est celle de chacune de ses séries. */
    @ParameterizedTest(name = "unité de temps = {0}")
    @EnumSource(value = TimeFrame.class, names = {"D", "HR"})
    @DisplayName("La taille par unité de temps est celle des séries de chaque instrument")
    void sizeShouldMatchEachInstrumentSerie(TimeFrame timeFrame) {
        int size = context.getSize(timeFrame);

        assertEquals(context.getCandleTimeSerie(Stock.AI, timeFrame).size(), size);
        assertEquals(context.getCandleTimeSerie(Stock.TTE, timeFrame).size(), size);
    }

    @Test
    @DisplayName("Rejette une unité de temps non chargée")
    void sizeShouldRejectUnloadedTimeFrame() {
        assertThrows(IllegalArgumentException.class, () -> context.getSize(TimeFrame.WK));
    }

    /** La vue avant coupure a moins de bougies horaires que le contexte complet, autant que sa série. */
    @Test
    @DisplayName("La taille d'une vue découpée est celle de ses séries")
    void sizeOfSplitViewShouldMatchItsSerie() {
        DataContext estimation = DataContextSplitter.split(context, TimeTools.fromDateTimeStringToLong("2023-02-22T14:00:00", ZoneIdEnum.EUROPE_PARIS)).estimation();

        int size = estimation.getSize(TimeFrame.HR);

        assertEquals(estimation.getCandleTimeSerie(Stock.AI, TimeFrame.HR).size(), size);
        assertTrue(size < context.getSize(TimeFrame.HR));
    }
}
