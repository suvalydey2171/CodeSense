package io.github.suvalydey2171.codesense.profiler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Runs each measurement mode and input size in a separate child JVM. */
public final class Profiler {
    public ProfileReport profile(ProfileRequest request) throws IOException, InterruptedException {
        List<Measurement> measurements = new ArrayList<>();
        for (int size : request.sizes()) {
            for (MeasurementMode mode : MeasurementMode.values()) {
                WorkerSamples samples = runChild(request, size, mode);
                measurements.add(Measurement.fromSamples(mode, size, samples.values(), samples.auxiliaryValues()));
            }
        }
        List<Measurement> timings = measurements.stream()
                .filter(measurement -> measurement.mode() == MeasurementMode.TIMING).toList();
        CurveFitter.Fit fit = new CurveFitter().fit(timings);
        return new ProfileReport(request.className(), request.methodName(), measurements, fit,
                System.getProperty("java.version"), System.getProperty("os.name") + " " + System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory(),
                java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments(),
                request.seed(), Instant.now());
    }

    public void writeCsv(ProfileReport report, Path output) throws IOException {
        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        List<String> lines = new ArrayList<>();
        lines.add("# class=" + report.className());
        lines.add("# method=" + report.methodName());
        lines.add("# fit_status=" + report.fit().model());
        lines.add("# best_fit_candidate=" + report.fit().bestCandidate());
        lines.add("# normalized_fit_error=" + report.fit().normalizedError());
        lines.add("# java_version=" + report.javaVersion());
        lines.add("# os=" + report.os());
        lines.add("# available_processors=" + report.availableProcessors());
        lines.add("# max_heap_bytes=" + report.maxHeapBytes());
        lines.add("# jvm_arguments=" + String.join(" ", report.jvmArguments()));
        lines.add("# seed=" + report.seed());
        lines.add("# created_at=" + report.createdAt());
        lines.add("mode,size,primary_metric,median,median_absolute_deviation,secondary_metric,secondary_median,samples,secondary_samples");
        for (Measurement measurement : report.measurements()) {
            lines.add(measurement.mode() + "," + measurement.size() + ","
                    + primaryMetric(measurement.mode()) + ","
                    + measurement.median().orElseThrow() + ","
                    + measurement.medianAbsoluteDeviation().orElseThrow() + ","
                    + secondaryMetric(measurement.mode()) + ","
                    + (measurement.auxiliaryMedian().isPresent() ? measurement.auxiliaryMedian().getAsLong() : "") + ","
                    + String.join(";", measurement.values().stream().map(String::valueOf).toList()) + ","
                    + String.join(";", measurement.auxiliaryValues().stream().map(String::valueOf).toList()));
        }
        Files.write(output, lines, StandardCharsets.UTF_8);
    }

    private WorkerSamples runChild(ProfileRequest request, int size, MeasurementMode mode)
            throws IOException, InterruptedException {
        String javaExecutable = Path.of(System.getProperty("java.home"), "bin",
                isWindows() ? "java.exe" : "java").toString();
        String classpath = System.getProperty("java.class.path") + java.io.File.pathSeparator
                + request.targetClassPath().toAbsolutePath();
        List<String> command = new ArrayList<>();
        command.add(javaExecutable);
        if (mode == MeasurementMode.COUNTS) command.add("-javaagent:" + agentJarPath() + "=" + request.className());
        command.add("-cp");
        command.add(classpath);
        command.add(MeasurementWorker.class.getName());
        command.add(request.className());
        command.add(request.methodName());
        command.add(Integer.toString(size));
        command.add(Integer.toString(request.scaledParameterIndex()));
        command.add(Integer.toString(request.warmups()));
        command.add(Integer.toString(request.repetitions()));
        command.add(mode.name());
        command.add(Long.toString(request.seed() + size));
        Process process = new ProcessBuilder(command).start();
        boolean finished = process.waitFor(request.timeoutSeconds(), java.util.concurrent.TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IOException("Measurement timed out after " + request.timeoutSeconds() + " seconds: " + mode + " at size " + size);
        }
        String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (process.exitValue() != 0) throw new IOException("Measurement failed for " + mode + " at size " + size + ": " + stderr);
        String[] fields = stdout.split("\\t", 3);
        if (fields.length != 3 || !fields[0].equals(mode.name())) throw new IOException("Unexpected worker output: " + stdout);
        List<Long> samples = parseSamples(fields[1]);
        List<Long> auxiliary = fields[2].equals("-") ? List.of() : parseSamples(fields[2]);
        if (samples.size() != request.repetitions()
                || (mode != MeasurementMode.TIMING && auxiliary.size() != request.repetitions())) {
            throw new IOException("Worker returned an unexpected number of samples");
        }
        return new WorkerSamples(samples, auxiliary);
    }

    private List<Long> parseSamples(String values) {
        return java.util.Arrays.stream(values.split(",")).map(Long::parseLong).toList();
    }

    private String primaryMetric(MeasurementMode mode) {
        return switch (mode) {
            case TIMING -> "elapsed_nanos";
            case MEMORY -> "allocated_bytes";
            case COUNTS -> "backward_branches";
        };
    }

    private String secondaryMetric(MeasurementMode mode) {
        return switch (mode) {
            case TIMING -> "";
            case MEMORY -> "retained_heap_delta_bytes";
            case COUNTS -> "method_calls";
        };
    }

    private String agentJarPath() throws IOException {
        try {
            return Path.of(Profiler.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toAbsolutePath().toString();
        } catch (java.net.URISyntaxException error) {
            throw new IOException("Could not locate the profiler agent JAR", error);
        }
    }

    private boolean isWindows() { return System.getProperty("os.name").toLowerCase().contains("win"); }

    private record WorkerSamples(List<Long> values, List<Long> auxiliaryValues) { }
}
