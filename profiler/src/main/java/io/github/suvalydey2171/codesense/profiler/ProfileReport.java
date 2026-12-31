package io.github.suvalydey2171.codesense.profiler;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Completed profiling sweep, including reproducibility metadata. */
public record ProfileReport(String className, String methodName, List<Measurement> measurements,
                            CurveFitter.Fit fit, String javaVersion, String os,
                            int availableProcessors, long maxHeapBytes, List<String> jvmArguments,
                            long seed, Instant createdAt, ProfileRequest request,
                            CurveFitter.Fit branchFit, CurveFitter.Fit allocationFit,
                            java.util.Map<Integer, LibrarySample> library) {
    public record LibrarySample(long estimatedWork, String receivers, boolean dominated) { }
    public ProfileReport {
        library = java.util.Map.copyOf(library);
        Objects.requireNonNull(className, "className");
        Objects.requireNonNull(methodName, "methodName");
        measurements = List.copyOf(Objects.requireNonNull(measurements, "measurements"));
        Objects.requireNonNull(fit, "fit");
        Objects.requireNonNull(javaVersion, "javaVersion");
        Objects.requireNonNull(os, "os");
        if (availableProcessors < 1 || maxHeapBytes < 1) throw new IllegalArgumentException("environment values must be positive");
        jvmArguments = List.copyOf(Objects.requireNonNull(jvmArguments, "jvmArguments"));
        Objects.requireNonNull(createdAt, "createdAt");
    }
}
