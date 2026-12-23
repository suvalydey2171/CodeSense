package io.github.suvalydey2171.codesense.core;

import java.util.Objects;
import java.util.regex.Pattern;

/** A named independent input-size dimension in a symbolic cost. */
public record Variable(String name) implements Comparable<Variable> {
    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    public Variable {
        Objects.requireNonNull(name, "name");
        if (!VALID_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Variable name must be an identifier: " + name);
        }
    }

    @Override
    public int compareTo(Variable other) {
        return name.compareTo(other.name);
    }
}
