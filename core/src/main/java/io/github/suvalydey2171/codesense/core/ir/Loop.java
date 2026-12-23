package io.github.suvalydey2171.codesense.core.ir;

import java.util.Objects;
import java.util.Optional;

/** A loop body and any iteration bound already established by an analysis pass. */
public record Loop(Block body, Optional<IterationBound> bound, boolean hasEarlyExit,
                   Optional<LoopHeader> header) implements Statement {
    public Loop {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(bound, "bound");
        Objects.requireNonNull(header, "header");
    }

    public Loop(Block body, Optional<IterationBound> bound, boolean hasEarlyExit) {
        this(body, bound, hasEarlyExit, Optional.empty());
    }

    public Loop(Block body) {
        this(body, Optional.empty(), false, Optional.empty());
    }
}
