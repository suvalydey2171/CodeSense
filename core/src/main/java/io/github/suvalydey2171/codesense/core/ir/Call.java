package io.github.suvalydey2171.codesense.core.ir;

import java.util.List;
import java.util.Objects;

/** A call identified by a language-neutral target name and argument expressions. */
public record Call(String target, List<String> arguments) implements Statement {
    public Call {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(arguments, "arguments");
        arguments = List.copyOf(arguments);
    }
}
