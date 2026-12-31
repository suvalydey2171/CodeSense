package io.github.suvalydey2171.codesense.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import io.github.suvalydey2171.codesense.parser.java.JavaSourceAnalyzer;
import io.github.suvalydey2171.codesense.profiler.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class HybridReportTest {
    @Test
    void reportLinksMeasurementsAndKeepsSpaceSeparate(@TempDir Path output) throws Exception {
        var analysis = new JavaSourceAnalyzer(true).analyze(
                "class Sample {void count(int[] data){for(int i=0;i<data.length;i++) {}}}", "count");
        var sizes = List.of(8, 16, 32, 64);
        var request = new ProfileRequest("Sample", "count", output, sizes, 0, 2, 5, 30, 2171);
        var rows = sizes.stream().map(n -> Measurement.fromSamples(MeasurementMode.TIMING,
                n, List.of(n * 20L), List.of())).toList();
        var fit = new CurveFitter().fit(rows);
        var measurements = new java.util.ArrayList<>(rows);
        for (int size : sizes) measurements.add(Measurement.fromSamples(MeasurementMode.COUNTS,
                size, List.of((long) size), List.of(0L)));
        var report = new ProfileReport("Sample", "count", measurements, fit, "25", "Sample OS", 1, 1000,
                List.of(), 2171, Instant.EPOCH, request, fit, fit, Map.of());
        new Profiler().writeCsv(report, output.resolve("RANDOM.csv"));
        HybridReport.write(output, analysis, List.of(report));
        String html = Files.readString(output.resolve("index.html"));
        assertTrue(html.contains("Worst-case time O(data)"));
        assertTrue(html.contains("Auxiliary space O(1)"));
        assertTrue(html.contains("RANDOM.svg"));
        assertTrue(html.contains("RANDOM-branches.svg"));
        assertTrue(html.contains("<td>64</td><td>1280</td><td>0</td><td>64</td>"));
        assertTrue(Files.readString(output.resolve("RANDOM-branches.svg")).contains("n=64, 64"));
        assertTrue(Files.readString(output.resolve("RANDOM.svg")).contains("n=64, 1280"));
        assertTrue(Files.readString(output.resolve("report.md")).contains("RANDOM.csv"));
        assertTrue(Files.readString(output.resolve("RANDOM.csv")).contains("elapsed_nanos"));
        assertTrue(Files.readString(output.resolve("RANDOM.svg")).contains("polyline"));
    }

    @Test
    void strongEvidenceNeedsCoverageAndAgreement() {
        assertEquals("STRONG EVIDENCE", HybridReport.reconcile("O(n)", "O(n)", "O(n)", false, true).confidence());
        assertEquals("MODERATE EVIDENCE", HybridReport.reconcile("O(n)", "O(n)", "O(n)", false, false).confidence());
        assertEquals("LOW CONFIDENCE", HybridReport.reconcile("O(n)", "O(n^2)", "O(n)", false, true).confidence());
    }

    @Test
    void excludesLibraryDominatedCounts() {
        var decision = HybridReport.reconcile("O(n^2)", "INCONCLUSIVE", "O(n)", true, true);
        assertEquals("INCONCLUSIVE", decision.confidence());
        assertEquals("O(n^2)", decision.estimate());
    }

    @Test
    void unknownStaticCanUseTimingOnlyWithLowConfidence() {
        var decision = HybridReport.reconcile("UNKNOWN", "O(n)", "O(n)", false, true);
        assertEquals("LOW CONFIDENCE", decision.confidence());
        assertEquals("O(n)", decision.estimate());
    }
}
