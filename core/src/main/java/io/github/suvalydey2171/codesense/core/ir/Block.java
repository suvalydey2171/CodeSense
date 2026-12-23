package io.github.suvalydey2171.codesense.core.ir;

import java.util.List;
import java.util.Objects;

/** An ordered sequence of statements. */
public record Block(List<Statement> statements) implements Statement {
    public Block {
        Objects.requireNonNull(statements, "statements");
        statements = List.copyOf(statements);
    }
}
