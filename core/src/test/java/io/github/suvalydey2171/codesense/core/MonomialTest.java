package io.github.suvalydey2171.codesense.core;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MonomialTest {
    private final Variable n = new Variable("n");
    private final Variable m = new Variable("m");

    @Test
    void oneHasNoFactors() {
        Monomial one = Monomial.one();

        assertTrue(one.variablePowers().isEmpty());
        assertTrue(one.logarithmPowers().isEmpty());
    }

    @Test
    void removesZeroPowers() {
        Monomial monomial = new Monomial(Map.of(n, 0, m, 2), Map.of(n, 0));

        assertEquals(Map.of(m, 2), monomial.variablePowers());
        assertTrue(monomial.logarithmPowers().isEmpty());
    }

    @Test
    void multiplicationAddsVariableAndLogarithmPowersWithoutChangingInputs() {
        Monomial left = new Monomial(Map.of(n, 2, m, 1), Map.of(n, 1));
        Monomial right = new Monomial(Map.of(n, 1, m, 3), Map.of(n, 2, m, 1));

        Monomial product = left.multiply(right);

        assertEquals(Map.of(n, 3, m, 4), product.variablePowers());
        assertEquals(Map.of(n, 3, m, 1), product.logarithmPowers());
        assertEquals(Map.of(n, 2, m, 1), left.variablePowers());
        assertEquals(Map.of(n, 1), left.logarithmPowers());
        assertEquals(Map.of(n, 1, m, 3), right.variablePowers());
    }

    @Test
    void returnedMapsCannotBeModified() {
        Monomial monomial = new Monomial(Map.of(n, 1), Map.of());

        assertThrows(UnsupportedOperationException.class,
                () -> monomial.variablePowers().put(m, 2));
        assertThrows(UnsupportedOperationException.class,
                () -> monomial.logarithmPowers().put(n, 1));
    }

    @Test
    void rejectsInvalidMapsAndNullMultiplicand() {
        assertThrows(NullPointerException.class, () -> new Monomial(null, Map.of()));
        assertThrows(NullPointerException.class, () -> new Monomial(Map.of(), null));
        assertThrows(IllegalArgumentException.class, () -> new Monomial(Map.of(n, -1), Map.of()));

        Map<Variable, Integer> nullExponent = new LinkedHashMap<>();
        nullExponent.put(n, null);
        assertThrows(NullPointerException.class, () -> new Monomial(nullExponent, Map.of()));
        assertThrows(NullPointerException.class, () -> Monomial.one().multiply(null));
    }

    @Test
    void equalityDoesNotDependOnInsertionOrder() {
        Map<Variable, Integer> first = new LinkedHashMap<>();
        first.put(n, 2);
        first.put(m, 1);
        Map<Variable, Integer> second = new LinkedHashMap<>();
        second.put(m, 1);
        second.put(n, 2);

        assertEquals(new Monomial(first, Map.of()), new Monomial(second, Map.of()));
    }

    @Test
    void dominanceRequiresAtLeastThePowerOfEveryFactor() {
        Monomial nSquared = new Monomial(Map.of(n, 2), Map.of());
        Monomial nLinear = new Monomial(Map.of(n, 1), Map.of());
        Monomial nm = new Monomial(Map.of(n, 1, m, 1), Map.of());
        Monomial mLinear = new Monomial(Map.of(m, 1), Map.of());

        assertTrue(nSquared.dominates(nLinear));
        assertTrue(nm.dominates(nLinear));
        assertTrue(nm.dominates(mLinear));
        assertTrue(nLinear.dominates(nLinear));
        org.junit.jupiter.api.Assertions.assertFalse(nLinear.dominates(mLinear));
        org.junit.jupiter.api.Assertions.assertFalse(nLinear.dominates(nm));
    }

    @Test
    void logarithmicPowersParticipateInDominance() {
        Monomial nLogSquared = new Monomial(Map.of(n, 1), Map.of(n, 2));
        Monomial nLog = new Monomial(Map.of(n, 1), Map.of(n, 1));

        assertTrue(nLogSquared.dominates(nLog));
        org.junit.jupiter.api.Assertions.assertFalse(nLog.dominates(nLogSquared));
    }

    @Test
    void substitutesVariablePowersAndLogarithms() {
        Monomial original = new Monomial(Map.of(n, 2), Map.of(n, 1));
        Monomial replacement = new Monomial(Map.of(m, 2), Map.of());

        Monomial result = original.substitute(Map.of(n, replacement));

        assertEquals(Map.of(m, 4), result.variablePowers());
        assertEquals(Map.of(m, 1), result.logarithmPowers());
    }

    @Test
    void leavesUnmappedVariablesAloneAndPreservesLogPowerUnderPowerSubstitution() {
        Monomial original = new Monomial(Map.of(n, 1), Map.of(m, 1));

        assertEquals(original, original.substitute(Map.of()));
        Monomial substituted = original.substitute(Map.of(m, new Monomial(Map.of(n, 2), Map.of())));
        assertEquals(Map.of(n, 1), substituted.variablePowers());
        assertEquals(Map.of(n, 1), substituted.logarithmPowers());
    }

    @Test
    void formatsPolynomialAndLogarithmicFactors() {
        Monomial value = new Monomial(Map.of(n, 2, m, 1), Map.of(n, 1));
        Monomial squaredLog = new Monomial(Map.of(), Map.of(n, 2));

        assertEquals("m * n^2 * log(n)", value.toString());
        assertEquals("(log(n))^2", squaredLog.toString());
        assertEquals("1", Monomial.one().toString());
    }

    @Test
    void exponentOverflowIsReported() {
        Monomial huge = new Monomial(Map.of(n, Integer.MAX_VALUE), Map.of());

        assertThrows(ArithmeticException.class, () -> huge.multiply(new Monomial(Map.of(n, 1), Map.of())));
    }
}
