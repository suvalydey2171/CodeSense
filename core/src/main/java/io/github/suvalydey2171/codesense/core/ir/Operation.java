package io.github.suvalydey2171.codesense.core.ir;

import java.util.Objects;

/** A non-control-flow operation whose cost is estimated by an analyzer pass. */
public record Operation(Kind kind, String description) implements Statement {
    public Operation {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(description, "description");
    }

    public enum Kind { WORK, ALLOCATION }
}
