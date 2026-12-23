package io.github.suvalydey2171.codesense.core;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CostTest {
    private final Variable n = new Variable("n");
    private final Variable m = new Variable("m");
    private Monomial term(Variable variable, int power) {
        return new Monomial(Map.of(variable, power), Map.of());
    }

    @Test
    void additionMergesDuplicatesAndRemovesDominatedTerms() {
        Cost nCost = Cost.of(term(n, 1));
        Cost result = Cost.of(term(n, 2)).add(nCost).add(nCost);

        assertEquals(Cost.of(term(n, 2)), result);
    }

    @Test
    void keepsTermsThatAreIncomparableAcrossDimensions() {
        Cost result = Cost.of(term(n, 1)).add(Cost.of(term(m, 1)));

        assertEquals(2, result.terms().size());
    }

    @Test
    void multiplicationDistributesAcrossSums() {
        Cost left = Cost.of(term(n, 1)).add(Cost.of(term(m, 1)));
        Cost result = left.multiply(Cost.of(term(n, 1)));

        assertEquals(2, result.terms().size());
        assertTrue(result.terms().stream().anyMatch(t -> t.variablePowers().equals(Map.of(n, 2))));
        assertTrue(result.terms().stream().anyMatch(t -> t.variablePowers().equals(Map.of(n, 1, m, 1))));
    }

    @Test
    void maxProducesSafeUpperBoundAndUnknownAbsorbsOperations() {
        Cost nCost = Cost.of(term(n, 1));
        Cost mCost = Cost.of(term(m, 1));

        assertEquals(nCost.add(mCost), nCost.max(mCost));
        assertTrue(Cost.unknown().add(nCost).isUnknown());
        assertTrue(Cost.unknown().multiply(nCost).isUnknown());
        assertTrue(Cost.unknown().max(nCost).isUnknown());
    }

    @Test
    void zeroIsEmptySumAndMultiplicationByItIsZero() {
        Cost zero = Cost.sumOf(java.util.List.of());

        assertTrue(zero.terms().isEmpty());
        assertEquals(zero, zero.multiply(Cost.one()));
    }

    @Test
    void rejectsNullOperands() {
        Cost cost = Cost.one();

        assertThrows(NullPointerException.class, () -> cost.add(null));
        assertThrows(NullPointerException.class, () -> cost.multiply(null));
        assertThrows(NullPointerException.class, () -> cost.max(null));
    }

    @Test
    void substitutionRewritesEveryTermAndPreservesUnknown() {
        Cost sum = Cost.of(term(n, 1)).add(Cost.of(term(m, 1)));
        Cost result = sum.substitute(Map.of(n, term(m, 2)));

        assertEquals(Cost.of(term(m, 2)), result);
        assertTrue(Cost.unknown().substitute(Map.of()).isUnknown());
        assertThrows(NullPointerException.class, () -> sum.substitute(null));
    }

    @Test
    void additionAndMultiplicationAreCommutativeAndAssociativeForSampleCosts() {
        Cost a = Cost.of(term(n, 1));
        Cost b = Cost.of(term(m, 1));
        Cost c = Cost.of(new Monomial(Map.of(n, 1, m, 1), Map.of()));

        assertEquals(a.add(b), b.add(a));
        assertEquals(a.add(b).add(c), a.add(b.add(c)));
        assertEquals(a.multiply(b), b.multiply(a));
        assertEquals(a.multiply(b).multiply(c), a.multiply(b.multiply(c)));
    }

    @Test
    void multiplicationDistributesOverAddition() {
        Cost a = Cost.of(term(n, 1));
        Cost b = Cost.of(term(m, 1));
        Cost c = Cost.of(term(n, 2));

        assertEquals(a.multiply(b.add(c)), a.multiply(b).add(a.multiply(c)));
    }

    @Test
    void formatsCostsInReadableNotation() {
        Cost cost = Cost.of(term(n, 1)).add(Cost.of(term(m, 1)));

        assertEquals("m + n", cost.toString());
        assertEquals("UNKNOWN", Cost.unknown().toString());
        assertEquals("0", Cost.sumOf(java.util.List.of()).toString());
    }
}
