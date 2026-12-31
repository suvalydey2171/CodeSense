package io.github.suvalydey2171.codesense.core;

import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;

/** One normalized product of input dimensions and logarithmic factors. */
public final class Monomial {
    private final NavigableMap<Variable, Integer> variablePowers;
    private final NavigableMap<Variable, Integer> logarithmPowers;

    public Monomial(Map<Variable, Integer> variablePowers,
                    Map<Variable, Integer> logarithmPowers) {
        this.variablePowers = normalize(variablePowers, "variablePowers");
        this.logarithmPowers = normalize(logarithmPowers, "logarithmPowers");
    }

    public static Monomial one() {
        return new Monomial(Map.of(), Map.of());
    }

    public NavigableMap<Variable, Integer> variablePowers() {
        return Collections.unmodifiableNavigableMap(variablePowers);
    }

    public NavigableMap<Variable, Integer> logarithmPowers() {
        return Collections.unmodifiableNavigableMap(logarithmPowers);
    }

    public Monomial multiply(Monomial other) {
        Objects.requireNonNull(other, "other");
        return new Monomial(addPowers(variablePowers, other.variablePowers),
                addPowers(logarithmPowers, other.logarithmPowers));
    }

    /**
     * Returns whether this monomial asymptotically dominates {@code other}.
     * Dimensions are treated as independent positive integers. The comparison
     * checks polynomial powers first and logarithmic powers on ties,
     * independently for each dimension. Thus n dominates (log(n))^2 but not log(m).
     */
    public boolean dominates(Monomial other) {
        Objects.requireNonNull(other, "other");
        if (!exponentsAtLeast(variablePowers, other.variablePowers)) return false;
        for (var entry : other.logarithmPowers.entrySet()) {
            Variable variable = entry.getKey();
            if (variablePowers.getOrDefault(variable, 0) > other.variablePowers.getOrDefault(variable, 0)) continue;
            if (logarithmPowers.getOrDefault(variable, 0) < entry.getValue()) return false;
        }
        return true;
    }

    /** Replaces variables using monomial expressions; unmapped variables stay unchanged. */
    public Monomial substitute(Map<Variable, Monomial> substitutions) {
        Objects.requireNonNull(substitutions, "substitutions");
        Monomial result = one();
        for (Map.Entry<Variable, Integer> factor : variablePowers.entrySet()) {
            Monomial replacement = replacementFor(factor.getKey(), substitutions);
            result = result.multiply(power(replacement, factor.getValue()));
        }
        for (Map.Entry<Variable, Integer> factor : logarithmPowers.entrySet()) {
            Variable variable = factor.getKey();
            Monomial replacement = replacementFor(variable, substitutions);
            if (replacement.variablePowers().size() != 1 || replacement.logarithmPowers().size() != 0) {
                throw new IllegalArgumentException("Logarithm substitution currently requires a single variable: " + variable);
            }
            Variable replacementVariable = replacement.variablePowers().firstKey();
            // log(m^k) = k * log(m); asymptotic costs ignore the constant k.
            Monomial logFactor = new Monomial(Map.of(),
                    Map.of(replacementVariable, factor.getValue()));
            result = result.multiply(logFactor);
        }
        return result;
    }

    private static Monomial replacementFor(Variable variable, Map<Variable, Monomial> substitutions) {
        Monomial replacement = substitutions.get(variable);
        return replacement == null ? new Monomial(Map.of(variable, 1), Map.of()) : replacement;
    }

    private static Monomial power(Monomial base, int exponent) {
        Monomial result = one();
        for (int i = 0; i < exponent; i++) result = result.multiply(base);
        return result;
    }

    private static boolean exponentsAtLeast(Map<Variable, Integer> candidate,
                                            Map<Variable, Integer> target) {
        for (Map.Entry<Variable, Integer> entry : target.entrySet()) {
            if (candidate.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    private static NavigableMap<Variable, Integer> normalize(Map<Variable, Integer> powers,
                                                              String fieldName) {
        Objects.requireNonNull(powers, fieldName);
        NavigableMap<Variable, Integer> result = new TreeMap<>();
        for (Map.Entry<Variable, Integer> entry : powers.entrySet()) {
            Variable variable = Objects.requireNonNull(entry.getKey(), fieldName + " variable");
            Integer exponent = Objects.requireNonNull(entry.getValue(), fieldName + " exponent");
            if (exponent < 0) {
                throw new IllegalArgumentException(fieldName + " exponents must be non-negative");
            }
            if (exponent > 0) {
                result.put(variable, exponent);
            }
        }
        return Collections.unmodifiableNavigableMap(result);
    }

    private static NavigableMap<Variable, Integer> addPowers(Map<Variable, Integer> left,
                                                              Map<Variable, Integer> right) {
        NavigableMap<Variable, Integer> result = new TreeMap<>(left);
        right.forEach((variable, exponent) -> result.merge(variable, exponent, Math::addExact));
        return result;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Monomial monomial)) return false;
        return variablePowers.equals(monomial.variablePowers)
                && logarithmPowers.equals(monomial.logarithmPowers);
    }

    @Override
    public int hashCode() {
        return Objects.hash(variablePowers, logarithmPowers);
    }

    @Override
    public String toString() {
        java.util.List<String> factors = new java.util.ArrayList<>();
        variablePowers.forEach((variable, exponent) -> factors.add(formatFactor(variable.name(), exponent)));
        logarithmPowers.forEach((variable, exponent) -> {
            String logarithm = "log(" + variable.name() + ")";
            factors.add(exponent == 1 ? logarithm : "(" + logarithm + ")^" + exponent);
        });
        return factors.isEmpty() ? "1" : String.join(" * ", factors);
    }

    private static String formatFactor(String name, int exponent) {
        return exponent == 1 ? name : name + "^" + exponent;
    }
}
