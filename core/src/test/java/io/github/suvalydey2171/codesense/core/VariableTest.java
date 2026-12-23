package io.github.suvalydey2171.codesense.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VariableTest {
    @Test
    void variablesWithTheSameNameAreEqualAndSortByName() {
        Variable n = new Variable("n");

        assertEquals(n, new Variable("n"));
        assertNotEquals(n, new Variable("m"));
        assertEquals(-1, new Variable("m").compareTo(n));
    }

    @Test
    void rejectsNullOrInvalidNames() {
        assertThrows(NullPointerException.class, () -> new Variable(null));
        assertThrows(IllegalArgumentException.class, () -> new Variable("input size"));
        assertThrows(IllegalArgumentException.class, () -> new Variable("2n"));
    }
}
