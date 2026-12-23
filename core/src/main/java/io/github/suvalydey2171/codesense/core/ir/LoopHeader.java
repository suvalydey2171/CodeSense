package io.github.suvalydey2171.codesense.core.ir;

import java.util.Objects;
import java.util.Optional;

/** Source facts about a loop that bound analysis can inspect or explain. */
public record LoopHeader(String inductionVariable, Optional<String> initialization,
                         String condition, Optional<String> update, Monotonicity monotonicity) {
    public LoopHeader {
        Objects.requireNonNull(inductionVariable, "inductionVariable");
        Objects.requireNonNull(initialization, "initialization");
        Objects.requireNonNull(condition, "condition");
        Objects.requireNonNull(update, "update");
        Objects.requireNonNull(monotonicity, "monotonicity");
    }

    public enum Monotonicity { INCREASING, DECREASING, MULTIPLICATIVE, UNKNOWN }
}
