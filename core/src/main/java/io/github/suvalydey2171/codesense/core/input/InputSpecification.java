package io.github.suvalydey2171.codesense.core.input;

import io.github.suvalydey2171.codesense.core.Variable;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Declares the independent input dimensions used by an analysis. */
public record InputSpecification(List<InputDimension> dimensions) {
    public InputSpecification {
        Objects.requireNonNull(dimensions, "dimensions");
        dimensions = List.copyOf(dimensions);
        Set<Variable> seen = new HashSet<>();
        for (InputDimension dimension : dimensions) {
            Objects.requireNonNull(dimension, "dimension");
            if (!seen.add(dimension.variable())) {
                throw new IllegalArgumentException("Duplicate input dimension: " + dimension.variable().name());
            }
        }
    }
}
