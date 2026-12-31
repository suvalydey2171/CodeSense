package io.github.suvalydey2171.codesense.profiler;

/** Measurement runs use separate child JVMs to keep instrumentation isolated. */
public enum MeasurementMode {
    TIMING,
    MEMORY,
    HEAP,
    COUNTS
}
