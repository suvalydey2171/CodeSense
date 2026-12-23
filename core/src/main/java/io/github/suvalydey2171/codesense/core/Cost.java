package io.github.suvalydey2171.codesense.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** An upper-bound cost: either UNKNOWN or a normalized sum of monomials. */
public final class Cost {
    private static final Cost UNKNOWN = new Cost(true, List.of());
    private final boolean unknown;
    private final List<Monomial> terms;

    private Cost(boolean unknown, Collection<Monomial> terms) {
        this.unknown = unknown;
        this.terms = unknown ? List.of() : normalize(terms);
    }

    public static Cost unknown() { return UNKNOWN; }

    public static Cost one() { return of(Monomial.one()); }

    public static Cost of(Monomial monomial) {
        return new Cost(false, List.of(Objects.requireNonNull(monomial, "monomial")));
    }

    public static Cost sumOf(Collection<Monomial> monomials) {
        return new Cost(false, Objects.requireNonNull(monomials, "monomials"));
    }

    public boolean isUnknown() { return unknown; }

    /** Returns an immutable, canonical list of terms. UNKNOWN has no terms. */
    public List<Monomial> terms() { return terms; }

    public Cost add(Cost other) {
        Objects.requireNonNull(other, "other");
        if (unknown || other.unknown) return UNKNOWN;
        List<Monomial> combined = new ArrayList<>(terms);
        combined.addAll(other.terms);
        return new Cost(false, combined);
    }

    public Cost multiply(Cost other) {
        Objects.requireNonNull(other, "other");
        if (unknown || other.unknown) return UNKNOWN;
        List<Monomial> products = new ArrayList<>();
        for (Monomial left : terms) {
            for (Monomial right : other.terms) products.add(left.multiply(right));
        }
        return new Cost(false, products);
    }

    /** Safe worst-case upper bound for alternative branches. */
    public Cost max(Cost other) {
        // A sum is a valid upper bound for either arm, including incomparable dimensions.
        return add(other);
    }

    /** Applies variable-to-monomial substitutions to every term. */
    public Cost substitute(Map<Variable, Monomial> substitutions) {
        Objects.requireNonNull(substitutions, "substitutions");
        if (unknown) return UNKNOWN;
        List<Monomial> replaced = new ArrayList<>(terms.size());
        for (Monomial term : terms) replaced.add(term.substitute(substitutions));
        return new Cost(false, replaced);
    }

    private static List<Monomial> normalize(Collection<Monomial> input) {
        Objects.requireNonNull(input, "terms");
        List<Monomial> unique = new ArrayList<>();
        for (Monomial term : input) {
            Objects.requireNonNull(term, "term");
            if (!unique.contains(term)) unique.add(term);
        }

        List<Monomial> result = new ArrayList<>();
        for (int i = 0; i < unique.size(); i++) {
            Monomial candidate = unique.get(i);
            boolean dominated = false;
            for (int j = 0; j < unique.size(); j++) {
                if (i != j && unique.get(j).dominates(candidate)) {
                    dominated = true;
                    break;
                }
            }
            if (!dominated) result.add(candidate);
        }
        result.sort((a, b) -> a.toString().compareTo(b.toString()));
        return List.copyOf(result);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Cost cost)) return false;
        return unknown == cost.unknown && terms.equals(cost.terms);
    }

    @Override
    public int hashCode() { return Objects.hash(unknown, terms); }

    @Override
    public String toString() {
        if (unknown) return "UNKNOWN";
        if (terms.isEmpty()) return "0";
        return String.join(" + ", terms.stream().map(Monomial::toString).toList());
    }
}
