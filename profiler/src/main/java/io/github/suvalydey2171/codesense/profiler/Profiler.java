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
        var library = new java.util.TreeMap<Integer, ProfileReport.LibrarySample>();
        for (int size : request.sizes()) {
            for (MeasurementMode mode : MeasurementMode.values()) {
                WorkerSamples samples = runChild(request, size, mode);
                Measurement row = Measurement.fromSamples(mode, size, samples.values(), samples.auxiliaryValues());
                measurements.add(row);
                if (mode == MeasurementMode.COUNTS) {
                    String[] parts = samples.library().split(":", 2);
                    long work = Long.parseLong(parts[0]);
                    if (!parts[1].equals("{}")) library.put(size, new ProfileReport.LibrarySample(work, parts[1],
                            work > row.median().orElseThrow() + row.auxiliaryMedian().orElseThrow()));
                }
            }
        }
        CurveFitter fitter = new CurveFitter();
        CurveFitter.Fit fit = fitter.fit(measurements);
        return new ProfileReport(request.className(), request.methodName(), measurements, fit,
                System.getProperty("java.version"), System.getProperty("os.name") + " " + System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory(),
                java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments(),
                request.seed(), Instant.now(), request, fitter.fit(measurements, MeasurementMode.COUNTS),
                fitter.fit(measurements, MeasurementMode.MEMORY), library);
    }

    public void writeCsv(ProfileReport report, Path output) throws IOException {
        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        List<String> lines = new ArrayList<>();
        lines.add("# class=" + report.className());
        lines.add("# method=" + report.methodName());
        ProfileRequest request = report.request();
        lines.add("# distribution=" + request.distribution());
        lines.add("# parameter=" + request.scaledParameterIndex());
        lines.add("# warmups=" + request.warmups());
        lines.add("# repetitions=" + request.repetitions());
        lines.add("# timeout_seconds=" + request.timeoutSeconds());
        lines.add("# tool_version=" + Profiler.class.getPackage().getImplementationVersion());
        lines.add("# fit_from_size=" + report.fit().firstSize());
        for (int size : request.sizes()) {
            var sample = report.library().get(size);
            if (sample != null) lines.add("# library_" + size + "=" + sample);
        }
        addFit(lines, "timing", report.fit());
        addFit(lines, "back_edges", report.branchFit());
        addFit(lines, "allocation", report.allocationFit());
        lines.add("# java_version=" + report.javaVersion());
        lines.add("# os=" + report.os());
        lines.add("# available_processors=" + report.availableProcessors());
        lines.add("# max_heap_bytes=" + report.maxHeapBytes());
        lines.add("# parent_jvm_arguments=" + String.join(" ", report.jvmArguments()));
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

    private void addFit(List<String> lines, String signal, CurveFitter.Fit fit) {
        lines.add("# " + signal + "_fit=" + fit.model());
        lines.add("# " + signal + "_candidate=" + fit.bestCandidate());
        lines.add("# " + signal + "_cv_error=" + fit.normalizedError());
        lines.add("# " + signal + "_reason=" + fit.reason());
        fit.slope().ifPresent(slope -> {
            lines.add("# " + signal + "_log_log_slope=" + slope.estimate());
            lines.add("# " + signal + "_slope_margin_95=" + slope.margin());
        });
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
        command.add(request.distribution().name());
        Path output = Files.createTempFile("codesense-worker-", ".txt");
        String stdout;
        try {
            Process process = new ProcessBuilder(command).redirectOutput(output.toFile())
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try {
                if (!process.waitFor(request.timeoutSeconds(), java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new IOException("Measurement timed out: " + mode + " at size " + size);
                }
                if (process.exitValue() != 0) throw new IOException("Measurement failed: " + mode + " at size " + size);
                stdout = Files.readString(output).trim();
            } finally {
                if (process.isAlive()) process.destroyForcibly().waitFor();
            }
        } finally {
            Files.deleteIfExists(output);
        }
        String[] fields = stdout.split("\\t", 4);
        if (fields.length != 4 || !fields[0].equals(mode.name())) throw new IOException("Unexpected worker output: " + stdout);
        List<Long> samples = parseSamples(fields[1]);
        List<Long> auxiliary = fields[2].equals("-") ? List.of() : parseSamples(fields[2]);
        if (samples.size() != request.repetitions()
                || (mode != MeasurementMode.TIMING && auxiliary.size() != request.repetitions())) {
            throw new IOException("Worker returned an unexpected number of samples");
        }
        return new WorkerSamples(samples, auxiliary, fields[3]);
    }

    private List<Long> parseSamples(String values) {
        return java.util.Arrays.stream(values.split(",")).map(Long::parseLong).toList();
    }

    private String primaryMetric(MeasurementMode mode) {
        return switch (mode) {
            case TIMING -> "elapsed_nanos";
            case MEMORY -> "allocated_bytes";
            case HEAP -> "sampled_peak_heap_bytes";
            case COUNTS -> "backward_branches";
        };
    }

    private String secondaryMetric(MeasurementMode mode) {
        return switch (mode) {
            case TIMING -> "";
            case MEMORY -> "retained_heap_delta_bytes";
            case HEAP -> "baseline_heap_bytes";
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

    private record WorkerSamples(List<Long> values, List<Long> auxiliaryValues, String library) { }
}
