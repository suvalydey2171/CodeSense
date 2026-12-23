package io.github.suvalydey2171.codesense.core.input;

import io.github.suvalydey2171.codesense.core.Variable;

import java.util.Objects;
import java.util.OptionalLong;

/** A named input-size dimension and its declared numeric range. */
public record InputDimension(Variable variable, String description, long minimum, OptionalLong maximum) {
    public InputDimension {
        Objects.requireNonNull(variable, "variable");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(maximum, "maximum");
        if (minimum < 1) throw new IllegalArgumentException("minimum must be at least 1");
        if (maximum.isPresent() && maximum.getAsLong() < minimum) {
            throw new IllegalArgumentException("maximum must be at least minimum");
        }
    }

    public static InputDimension unbounded(Variable variable, String description) {
        return new InputDimension(variable, description, 1, OptionalLong.empty());
    }
}
