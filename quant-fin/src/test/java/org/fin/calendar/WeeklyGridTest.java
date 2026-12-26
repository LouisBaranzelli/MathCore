package org.fin.calendar;

import org.fin.instruments.Stock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Un vendredi férié ne doit ni supprimer sa semaine, ni décaler la grille hebdomadaire sur les jeudis. */
@DisplayName("Grille hebdomadaire autour des vendredis fériés")
class WeeklyGridTest {

    // 01/05/2026 et 25/12/2026 sont des vendredis fériés, au milieu ou à la fin de la grille.
    @ParameterizedTest(name = "du {0} au {1} : {2} semaines jusqu''au {3}")
    @CsvSource({
            "2026-04-20T00:00:00, 2026-05-16T12:00:00, 4, 2026-05-15T00:00:00",
            "2026-01-05T00:00:00, 2026-12-24T12:00:00, 50, 2026-12-18T00:00:00",
            "2026-01-05T00:00:00, 2026-12-26T12:00:00, 51, 2026-12-25T00:00:00",
            "2026-01-05T00:00:00, 2027-01-04T12:00:00, 52, 2027-01-01T00:00:00"
    })
    @DisplayName("La grille contient tous les vendredis, fériés ou non")
    void shouldContainEveryFriday(String start, String end, int expectedSize, String expectedLast) {
        TimeGrid grid = AlignerService.getExpectedGrid(Stock.TTE, TimeFrame.WK, utc(start), utc(end));

        long last = utc(expectedLast);
        List<Long> fridays = LongStream.range(0, expectedSize)
                .map(i -> last - (expectedSize - 1 - i) * TimeFrame.WK.getDuration().toSeconds()).boxed().toList();
        assertEquals(fridays, IntStream.range(0, grid.size()).mapToObj(grid::getTimeStamp).toList());
    }

    private static long utc(String dateTime) {
        return TimeTools.fromDateTimeStringToLong(dateTime, ZoneIdEnum.UTC);
    }
}
