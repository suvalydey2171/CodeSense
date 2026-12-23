package io.github.suvalydey2171.codesense.core.ir;

import java.util.Objects;
import java.util.Optional;

/** Two alternative control-flow branches and their source condition. */
public record Conditional(String condition, Block thenBranch, Optional<Block> elseBranch)
        implements Statement {
    public Conditional {
        Objects.requireNonNull(condition, "condition");
        Objects.requireNonNull(thenBranch, "thenBranch");
        Objects.requireNonNull(elseBranch, "elseBranch");
    }
}
