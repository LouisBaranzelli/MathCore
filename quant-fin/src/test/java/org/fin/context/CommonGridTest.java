package org.fin.context;

import org.fin.candles.Candle;
import org.fin.candles.CandleTimeSerie;
import org.fin.instruments.Instrument;
import org.fin.loading.DataLoader;
import org.fin.loading.LoadingException;
import org.fin.loading.NotLastDataException;
import org.fin.loading.VectorDataLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérifie que toutes les séries d'un contexte sont posées sur la grille commune et que les trous sont limités à 5 %. */
@DisplayName("FullDataContext : grille commune et seuil de dates complétées")
class CommonGridTest {

    private static final Instrument PARIS = new TestInstrument("PARIS", ZoneIdEnum.EUROPE_PARIS);
    private static final Instrument LONDON = new TestInstrument("LONDON", ZoneIdEnum.EUROPE_LONDON);
    private static final long FIVE_DAYS = 5 * 86_400;

    // 20 jours ouvrés, du lundi 06/02/2023 au vendredi 03/03/2023, clôturé le samedi à 0 h UTC : une date vaut 5 %.
    private static final long START = utc("2023-02-03T12:00:00");
    private static final long END = utc("2023-03-04T00:00:00");

    private record TestInstrument(String getTicker, ZoneIdEnum getZoneIdEnum) implements Instrument {
        @Override
        public String getLabel() {
            return getTicker;
        }
    }

    /** Une bougie par date attendue, sauf aux positions manquantes de PARIS ; la clôture est la position de la bougie. */
    private record LoaderWithHoles(Set<Integer> missing) implements DataLoader {
        @Override
        public List<Candle> load(long start, long end, Instrument instrument, TimeFrame timeFrame) throws LoadingException {
            if (instrument.getTicker().startsWith("UNKNOWN")) {
                throw new LoadingException("unknown instrument");
            }
            List<Long> dates = VectorDataLoader.validDates(instrument, timeFrame, start, end);
            List<Candle> candles = new ArrayList<>();
            IntStream.range(0, dates.size())
                    .filter(i -> !(instrument.equals(PARIS) && missing.contains(i)))
                    .forEach(i -> candles.add(Candle.ofAny(instrument, dates.get(i), i, i, i, i, 0.0)));
            return candles;
        }

        @Override
        public String getLabel() {
            return "loader with holes";
        }

        @Override
        public void onSuccessLoading(Instrument instrument, TimeFrame timeFrame, List<Candle> candles) {
        }
    }

    // Vendredi 24/02 : Paris va de 8 h à 16 h UTC, Londres de 9 h à 17 h UTC. Il reste 9 h à 16 h UTC, soit 8 bougies.
    @Test
    @DisplayName("En HR, Paris et Londres ne gardent que leurs heures communes, aux mêmes instants")
    void shouldAlignHourlySeriesOnCommonHours() throws DataContextException {
        FullDataContext context = context(utc("2023-02-24T00:00:00"), utc("2023-02-24T20:00:00"), Set.of(), TimeFrame.HR);

        long[] paris = dates(context.getCandleTimeSerie(PARIS, TimeFrame.HR));
        assertEquals(8, paris.length);
        assertEquals(utc("2023-02-24T09:00:00"), paris[0]);
        assertEquals(utc("2023-02-24T16:00:00"), paris[7]);
        assertArrayEquals(paris, dates(context.getCandleTimeSerie(LONDON, TimeFrame.HR)));
    }

    @Test
    @DisplayName("Une date manquante sur 20 (5 %) est complétée par la dernière valeur passée")
    void shouldCompleteUpToFivePercent() throws DataContextException {
        FullDataContext context = context(START, END, Set.of(10), TimeFrame.D);

        CandleTimeSerie paris = context.getCandleTimeSerie(PARIS, TimeFrame.D);
        assertEquals(20, paris.size());
        assertEquals(9.0, paris.getCandle(10).close());
        assertEquals(11.0, paris.getCandle(11).close());
        assertArrayEquals(dates(context.getCandleTimeSerie(LONDON, TimeFrame.D)), dates(paris));
    }

    @Test
    @DisplayName("Deux dates manquantes sur 20 (10 %) lèvent une erreur qui nomme l'instrument et l'unité de temps")
    void shouldRejectMoreThanFivePercent() {
        DataContextException error = assertThrows(DataContextException.class, () -> context(START, END, Set.of(5, 10), TimeFrame.D));

        assertEquals("Incomplete data: PARIS D: 2 of 20 dates missing (10.0 %), maximum is 5.0 %", error.getMessage());
    }

    // Compléter la première date demanderait la valeur suivante, donc du futur.
    @Test
    @DisplayName("Une première date manquante lève une erreur, même sous 5 %")
    void shouldRejectMissingFirstDate() {
        DataContextException error = assertThrows(DataContextException.class, () -> context(START, END, Set.of(0), TimeFrame.D));

        assertTrue(error.getMessage().contains("PARIS D"));
    }

    // 1 date manquante sur 20 : le seuil de 5 % est respecté, mais c'est la bougie du vendredi 03/03.
    @Test
    @DisplayName("Une dernière date manquante lève une erreur qui donne la date attendue et la dernière reçue, même sous 5 %")
    void shouldRejectMissingLastDate() {
        DataContextException error = assertThrows(DataContextException.class, () -> context(START, END, Set.of(19), TimeFrame.D));

        assertEquals("Instruments not loaded: PARIS [PARIS D: last candle missing, expected 2023-03-03T00:00Z, last received 2023-03-02T00:00Z]", error.getMessage());
        assertInstanceOf(NotLastDataException.class, error.getCause());
    }

    // En hiver, Tokyo va de 0 h à 8 h UTC et Londres de 9 h à 17 h UTC.
    @Test
    @DisplayName("Des instruments sans aucune heure commune lèvent une erreur")
    void shouldRejectInstrumentsWithoutCommonDate() {
        Instrument tokyo = new TestInstrument("TOKYO", ZoneIdEnum.ASIA_TOKYO);

        assertThrows(DataContextException.class, () -> new FullDataContext(START, END,
                new LastObservationCarriedForwardStrategy(FIVE_DAYS, 0.0), List.of(new LoaderWithHoles(Set.of())),
                List.of(LONDON, tokyo), List.of(TimeFrame.HR)));
    }

    // LONDON se charge, les deux autres non : le message doit nommer les deux, pas seulement le premier.
    @Test
    @DisplayName("Des instruments qu'aucun loader ne fournit lèvent une erreur qui les nomme tous")
    void shouldRejectInstrumentsWithoutLoader() {
        Instrument first = new TestInstrument("UNKNOWN 1", ZoneIdEnum.EUROPE_PARIS);
        Instrument second = new TestInstrument("UNKNOWN 2", ZoneIdEnum.EUROPE_PARIS);

        DataContextException error = assertThrows(DataContextException.class, () -> new FullDataContext(START, END,
                new LastObservationCarriedForwardStrategy(FIVE_DAYS, 0.0), List.of(new LoaderWithHoles(Set.of())),
                List.of(first, LONDON, second), List.of(TimeFrame.D)));

        assertEquals("Instruments not loaded: UNKNOWN 1 [unknown instrument;], UNKNOWN 2 [unknown instrument;]", error.getMessage());
    }

    private static FullDataContext context(long start, long end, Set<Integer> missing, TimeFrame timeFrame) throws DataContextException {
        return new FullDataContext(start, end, new LastObservationCarriedForwardStrategy(FIVE_DAYS, 0.0),
                List.of(new LoaderWithHoles(missing)), List.of(PARIS, LONDON), List.of(timeFrame));
    }

    private static long[] dates(CandleTimeSerie serie) {
        return IntStream.range(0, serie.size()).mapToLong(serie::getTimestamp).toArray();
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }
}
