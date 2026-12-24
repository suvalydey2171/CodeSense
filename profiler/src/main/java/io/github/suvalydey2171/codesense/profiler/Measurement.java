package io.github.suvalydey2171.codesense.profiler;

import java.util.List;
import java.util.Objects;
import java.util.OptionalLong;

/** Raw samples and medians returned from one fresh-JVM measurement run. */
public record Measurement(MeasurementMode mode, int size, List<Long> values,
                          List<Long> auxiliaryValues, OptionalLong median,
                          OptionalLong medianAbsoluteDeviation, OptionalLong auxiliaryMedian) {
    public Measurement {
        Objects.requireNonNull(mode, "mode");
        values = List.copyOf(Objects.requireNonNull(values, "values"));
        auxiliaryValues = List.copyOf(Objects.requireNonNull(auxiliaryValues, "auxiliaryValues"));
        Objects.requireNonNull(median, "median");
        Objects.requireNonNull(medianAbsoluteDeviation, "medianAbsoluteDeviation");
        Objects.requireNonNull(auxiliaryMedian, "auxiliaryMedian");
    }

    public static Measurement fromSamples(MeasurementMode mode, int size, List<Long> samples, List<Long> auxiliarySamples) {
        List<Long> sorted = samples.stream().sorted().toList();
        long middle = median(sorted);
        List<Long> deviations = sorted.stream().map(value -> Math.abs(value - middle)).sorted().toList();
        OptionalLong auxiliary = auxiliarySamples.isEmpty() ? OptionalLong.empty()
                : OptionalLong.of(median(auxiliarySamples.stream().sorted().toList()));
        return new Measurement(mode, size, samples, auxiliarySamples,
                OptionalLong.of(middle), OptionalLong.of(median(deviations)), auxiliary);
    }

    private static long median(List<Long> sorted) {
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle)
                : sorted.get(middle - 1) + (sorted.get(middle) - sorted.get(middle - 1)) / 2;
    }
}
