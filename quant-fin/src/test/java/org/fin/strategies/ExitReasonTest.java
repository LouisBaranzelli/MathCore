package org.fin.strategies;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Tests de {@link ExitReason#of} : chaque cause d'invalidité a son motif de sortie. */
@DisplayName("Motif de sortie d'une relation invalide")
class ExitReasonTest {

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = Validity.class, mode = EnumSource.Mode.EXCLUDE, names = "VALID")
    @DisplayName("Garde le nom de la cause")
    void shouldKeepCause(Validity validity) {
        assertEquals(validity.name(), ExitReason.of(validity).name());
    }

    @Test
    @DisplayName("Refuse une relation valide")
    void shouldRejectValidRelation() {
        assertThrows(IllegalArgumentException.class, () -> ExitReason.of(Validity.VALID));
    }
}
