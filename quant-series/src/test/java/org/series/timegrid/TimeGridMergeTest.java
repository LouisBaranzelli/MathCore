package org.series.timegrid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.series.TimeTools;
import org.series.ZoneIdEnum;

import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Vérifie les dates retenues par l'union et par l'intersection : ordre, absence de doublon et cas vides. */
@DisplayName("TimeGridFactory : union et intersection de grilles")
class TimeGridMergeTest {

    private TimeGrid grid;

    @BeforeEach
    void setUp() {
        grid = new IrregularTimeGrid(new long[]{1000L, 2000L, 3000L});
    }

    @Test
    @DisplayName("union : fusionne des grilles décalées sans dupliquer les dates communes")
    void shouldMergeOverlappingGrids() {
        TimeGrid shifted = new IrregularTimeGrid(new long[]{2000L, 3000L, 4000L});

        assertArrayEquals(new long[]{1000L, 2000L, 3000L, 4000L}, datesOf(TimeGridFactory.union(List.of(grid, shifted))));
    }

    @Test
    @DisplayName("union : le résultat ne dépend pas de l'ordre des grilles")
    void shouldNotDependOnGridOrder() {
        TimeGrid earlier = new IrregularTimeGrid(new long[]{100L, 1500L});

        long[] expected = {100L, 1000L, 1500L, 2000L, 3000L};
        assertArrayEquals(expected, datesOf(TimeGridFactory.union(List.of(grid, earlier))));
        assertArrayEquals(expected, datesOf(TimeGridFactory.union(List.of(earlier, grid))));
    }

    @Test
    @DisplayName("union : fusionne plus de deux grilles, y compris une date commune à toutes")
    void shouldMergeMoreThanTwoGrids() {
        TimeGrid second = new IrregularTimeGrid(new long[]{2000L, 5000L});
        TimeGrid third = new IrregularTimeGrid(new long[]{500L, 2000L});

        assertArrayEquals(new long[]{500L, 1000L, 2000L, 3000L, 5000L},
                datesOf(TimeGridFactory.union(List.of(grid, second, third))));
    }

    @Test
    @DisplayName("union et intersection d'une seule grille contiennent les mêmes dates")
    void shouldKeepSingleGrid() {
        assertArrayEquals(new long[]{1000L, 2000L, 3000L}, datesOf(TimeGridFactory.union(List.of(grid))));
        assertArrayEquals(new long[]{1000L, 2000L, 3000L}, datesOf(TimeGridFactory.intersection(List.of(grid))));
    }

    @Test
    @DisplayName("intersection : ne garde que les dates communes à deux grilles")
    void shouldKeepOnlyCommonDates() {
        TimeGrid shifted = new IrregularTimeGrid(new long[]{2000L, 3000L, 4000L});

        assertArrayEquals(new long[]{2000L, 3000L}, datesOf(TimeGridFactory.intersection(List.of(grid, shifted))));
    }

    // 1000 et 3000 sont dans deux grilles sur trois : cela ne suffit pas.
    @Test
    @DisplayName("intersection : une date absente d'une seule grille est écartée")
    void shouldRequireDateInEveryGrid() {
        TimeGrid second = new IrregularTimeGrid(new long[]{1000L, 2000L});
        TimeGrid third = new IrregularTimeGrid(new long[]{2000L, 3000L});

        assertArrayEquals(new long[]{2000L}, datesOf(TimeGridFactory.intersection(List.of(grid, second, third))));
    }

    @Test
    @DisplayName("intersection : rejette des grilles sans aucune date commune")
    void shouldRejectDisjointGrids() {
        TimeGrid disjoint = new IrregularTimeGrid(new long[]{1500L, 2500L});

        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.intersection(List.of(grid, disjoint)));
    }

    // Même jour, mais minuit à Londres tombe une heure après minuit à Paris : ce sont deux instants distincts.
    @Test
    @DisplayName("Minuit dans deux fuseaux différents : deux dates pour l'union, aucune pour l'intersection")
    void shouldKeepBothMidnightsForDifferentZones() {
        TimeGrid paris = new IrregularTimeGrid(new long[]{midnight(ZoneIdEnum.EUROPE_PARIS)});
        TimeGrid london = new IrregularTimeGrid(new long[]{midnight(ZoneIdEnum.EUROPE_LONDON)});

        assertEquals(2, TimeGridFactory.union(List.of(paris, london)).size());
        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.intersection(List.of(paris, london)));
    }

    @Test
    @DisplayName("Rejette une collection nulle, vide ou contenant une grille nulle")
    void shouldRejectInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.union(null));
        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.union(List.of()));
        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.union(Arrays.asList(grid, null)));
        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.intersection(null));
        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.intersection(List.of()));
        assertThrows(IllegalArgumentException.class, () -> TimeGridFactory.intersection(Arrays.asList(grid, null)));
    }

    private static long midnight(ZoneIdEnum zone) {
        return TimeTools.fromZonedDateTimeToLong(ZonedDateTime.of(2026, 7, 17, 0, 0, 0, 0, zone.getZoneId()));
    }

    private static long[] datesOf(TimeGrid timeGrid) {
        return IntStream.range(0, timeGrid.size()).mapToLong(timeGrid::getTimeStamp).toArray();
    }
}
