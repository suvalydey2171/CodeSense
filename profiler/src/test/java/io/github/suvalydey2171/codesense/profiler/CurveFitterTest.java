package io.github.suvalydey2171.codesense.profiler;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CurveFitterTest {
    @Test
    void selectsQuadraticModelForQuadraticMeasurements() {
        List<Measurement> measurements = List.of(10, 20, 40, 80).stream()
                .map(size -> Measurement.fromSamples(MeasurementMode.TIMING, size,
                        List.of((long) size * size * 10), List.of()))
                .toList();

        assertEquals("O(n^2)", new CurveFitter().fit(measurements).model());
    }

    @Test
    void requiresAtLeastFourTimingSizes() {
        List<Measurement> measurements = List.of(
                Measurement.fromSamples(MeasurementMode.TIMING, 10, List.of(100L), List.of()),
                Measurement.fromSamples(MeasurementMode.TIMING, 20, List.of(200L), List.of()));

        assertThrows(IllegalArgumentException.class, () -> new CurveFitter().fit(measurements));
    }

    @Test
    void reportsMedianAndMedianAbsoluteDeviation() {
        Measurement measurement = Measurement.fromSamples(MeasurementMode.TIMING, 10,
                List.of(100L, 200L, 300L), List.of());

        assertEquals(200L, measurement.median().orElseThrow());
        assertEquals(100L, measurement.medianAbsoluteDeviation().orElseThrow());
    }

    @Test
    void labelsNoisyMeasurementsInconclusive() {
        List<Measurement> measurements = List.of(
                Measurement.fromSamples(MeasurementMode.TIMING, 10, List.of(100L), List.of()),
                Measurement.fromSamples(MeasurementMode.TIMING, 20, List.of(90L), List.of()),
                Measurement.fromSamples(MeasurementMode.TIMING, 40, List.of(130L), List.of()),
                Measurement.fromSamples(MeasurementMode.TIMING, 80, List.of(110L), List.of()));

        assertEquals("INCONCLUSIVE", new CurveFitter().fit(measurements).model());
    }
}
