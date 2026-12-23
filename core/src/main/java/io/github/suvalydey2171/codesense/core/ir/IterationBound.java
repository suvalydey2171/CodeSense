package io.github.suvalydey2171.codesense.core.ir;

import io.github.suvalydey2171.codesense.core.Cost;

import java.util.Objects;

/** An established asymptotic upper bound on a loop's iteration count. */
public record IterationBound(Cost cost, Evidence evidence) {
    public IterationBound {
        Objects.requireNonNull(cost, "cost");
        Objects.requireNonNull(evidence, "evidence");
    }

    public enum Evidence {
        /** Derived from a source-level loop condition and induction update. */
        STATIC,
        /** Supplied by the input specification or a user annotation. */
        DECLARED
    }
}
