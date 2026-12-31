package io.github.suvalydey2171.codesense.profiler;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Configuration for a one-dimensional profiling sweep. */
public record ProfileRequest(String className, String methodName, Path targetClassPath,
                             List<Integer> sizes, int scaledParameterIndex, int warmups,
                             int repetitions, int timeoutSeconds, long seed, Distribution distribution) {
    public enum Distribution { RANDOM, SORTED, REVERSE, EQUAL }

    public ProfileRequest(String className, String methodName, Path targetClassPath,
                          List<Integer> sizes, int scaledParameterIndex, int warmups,
                          int repetitions, int timeoutSeconds, long seed) {
        this(className, methodName, targetClassPath, sizes, scaledParameterIndex, warmups,
                repetitions, timeoutSeconds, seed, Distribution.RANDOM);
    }

    public ProfileRequest {
        Objects.requireNonNull(className, "className");
        Objects.requireNonNull(methodName, "methodName");
        Objects.requireNonNull(targetClassPath, "targetClassPath");
        Objects.requireNonNull(sizes, "sizes");
        Objects.requireNonNull(distribution, "distribution");
        sizes = sizes.stream().sorted().toList();
        if (className.isBlank() || methodName.isBlank()) throw new IllegalArgumentException("className and methodName must not be blank");
        if (sizes.size() < 4 || sizes.stream().anyMatch(size -> size < 1)) throw new IllegalArgumentException("at least four positive sizes are required for curve fitting");
        if (new HashSet<>(sizes).size() != sizes.size()) throw new IllegalArgumentException("sizes must be unique");
        if (warmups < 0 || repetitions < 1 || timeoutSeconds < 1) throw new IllegalArgumentException("warmups must be non-negative and repetitions/timeout must be positive");
        if (scaledParameterIndex < 0) throw new IllegalArgumentException("scaledParameterIndex must be non-negative");
    }
}
