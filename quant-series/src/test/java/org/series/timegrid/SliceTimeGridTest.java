package org.series.timegrid;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Vérifie que la vue expose les bonnes dates et que ses index sont relatifs à la vue, pas à la source. */
@DisplayName("SliceTimeGrid : vue sur une grille temporelle")
class SliceTimeGridTest {

    private TimeGrid source;
    private SliceTimeGrid slice;

    @BeforeEach
    void setUp() {
        source = new IrregularTimeGrid(new long[]{1000L, 2000L, 3000L, 4000L, 5000L});
        slice = new SliceTimeGrid(source, 1, 4); // [2000, 3000, 4000]
    }

    @Test
    @DisplayName("Expose la taille et les dates de la plage demandée")
    void shouldExposeRequestedRange() {
        assertEquals(3, slice.size());
        assertEquals(2000L, slice.getTimeStamp(0));
        assertEquals(3000L, slice.getTimeStamp(1));
        assertEquals(4000L, slice.getTimeStamp(2));
    }

    @Test
    @DisplayName("Une vue couvrant toute la source est acceptée")
    void shouldAcceptFullRange() {
        SliceTimeGrid full = new SliceTimeGrid(source, 0, 5);

        assertEquals(5, full.size());
        assertEquals(-1, full.floorIndex(999L));
        assertEquals(4, full.floorIndex(9999L));
    }

    @ParameterizedTest(name = "[{0}, {1}[")
    @CsvSource({"-1, 3", "2, 6", "3, 3", "4, 2"})
    @DisplayName("Rejette les bornes hors de la source ou une plage vide")
    void shouldRejectInvalidBoundaries(int start, int endExcluded) {
        assertThrows(IndexOutOfBoundsException.class, () -> new SliceTimeGrid(source, start, endExcluded));
    }

    @Test
    @DisplayName("Rejette une source nulle")
    void shouldRejectNullSource() {
        assertThrows(IllegalArgumentException.class, () -> new SliceTimeGrid(null, 0, 2));
    }

    // Dans la source, ces index désignent 1000 et 5000 : ils ne doivent pas être lisibles à travers la vue.
    @ParameterizedTest
    @ValueSource(ints = {-1, 3})
    @DisplayName("getTimeStamp refuse un index hors de la vue, même valide dans la source")
    void shouldRejectIndexOutsideSlice(int index) {
        assertThrows(IndexOutOfBoundsException.class, () -> slice.getTimeStamp(index));
    }

    @ParameterizedTest(name = "floorIndex({0}) = {1}")
    @CsvSource({
            "500, -1",  // avant la source
            "1000, -1", // dans la source, avant la vue
            "1999, -1",
            "2000, 0",  // première date de la vue
            "2500, 0",  // entre deux dates
            "3000, 1",
            "4000, 2",  // dernière date de la vue
            "5000, 2",  // dans la source, après la vue
            "9999, 2"   // après la source
    })
    @DisplayName("floorIndex renvoie un index relatif à la vue et borné à celle-ci")
    void shouldReturnFloorIndexRelativeToSlice(long timestamp, int expected) {
        assertEquals(expected, slice.floorIndex(timestamp));
    }

    @Test
    @DisplayName("Une vue de vue cumule les décalages")
    void shouldSupportNestedSlices() {
        SliceTimeGrid nested = new SliceTimeGrid(slice, 1, 3); // [3000, 4000]

        assertEquals(2, nested.size());
        assertEquals(3000L, nested.getTimeStamp(0));
        assertEquals(4000L, nested.getTimeStamp(1));
        assertEquals(-1, nested.floorIndex(2000L));
        assertEquals(1, nested.floorIndex(5000L));
    }

    @Test
    @DisplayName("Une vue de vue est bornée par sa vue parente, pas par la source")
    void shouldBoundNestedSliceByParentSlice() {
        assertThrows(IndexOutOfBoundsException.class, () -> new SliceTimeGrid(slice, 1, 4));
    }

    @ParameterizedTest(name = "[{0}, {1}] -> {2} à {3}")
    @CsvSource({
            "2000, 4000, 2000, 4000", // bornes dans la grille, incluses
            "1500, 4500, 2000, 4000", // bornes entre deux dates
            "3000, 3000, 3000, 3000", // une seule date
            "500, 2000, 1000, 2000",  // déborde avant la source
            "4000, 9999, 4000, 5000"  // déborde après la source
    })
    @DisplayName("between garde les dates comprises entre les bornes incluses")
    void shouldSliceBetweenDates(long start, long end, long expectedFirst, long expectedLast) {
        SliceTimeGrid result = SliceTimeGrid.between(source, start, end);

        assertEquals(expectedFirst, result.getTimeStamp(0));
        assertEquals(expectedLast, result.getTimeStamp(result.size() - 1));
    }

    // Long.MIN_VALUE et Long.MAX_VALUE peuvent servir de « pas de borne » : aucun débordement ne doit se produire.
    @Test
    @DisplayName("between accepte les valeurs extrêmes de long comme bornes ouvertes")
    void shouldAcceptExtremeBounds() {
        assertEquals(5, SliceTimeGrid.between(source, Long.MIN_VALUE, Long.MAX_VALUE).size());
    }

    @Test
    @DisplayName("between sur une vue ne sort pas de cette vue")
    void shouldStayInsideParentSlice() {
        SliceTimeGrid result = SliceTimeGrid.between(slice, 1000L, 5000L);

        assertEquals(3, result.size());
        assertEquals(2000L, result.getTimeStamp(0));
        assertEquals(4000L, result.getTimeStamp(2));
    }

    @ParameterizedTest(name = "[{0}, {1}]")
    @CsvSource({
            "6000, 7000", // après la source
            "100, 900",   // avant la source
            "2100, 2900", // entre deux dates
            "4000, 2000"  // bornes inversées
    })
    @DisplayName("between rejette une plage sans aucune date")
    void shouldRejectRangeWithoutDates(long start, long end) {
        assertThrows(IndexOutOfBoundsException.class, () -> SliceTimeGrid.between(source, start, end));
    }

    @Test
    @DisplayName("between rejette une source nulle")
    void shouldRejectNullSourceInBetween() {
        assertThrows(IllegalArgumentException.class, () -> SliceTimeGrid.between(null, 1000L, 2000L));
    }
}
