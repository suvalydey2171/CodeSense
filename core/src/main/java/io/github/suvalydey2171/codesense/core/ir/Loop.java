package io.github.suvalydey2171.codesense.core.ir;

import java.util.Objects;
import java.util.Optional;

/** A loop body and any iteration bound already established by an analysis pass. */
public record Loop(Block body, Optional<IterationBound> bound, boolean hasEarlyExit) implements Statement {
    public Loop {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(bound, "bound");
    }

    public Loop(Block body) {
        this(body, Optional.empty(), false);
    }
}
