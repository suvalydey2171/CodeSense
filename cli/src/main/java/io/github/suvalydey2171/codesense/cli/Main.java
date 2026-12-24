package io.github.suvalydey2171.codesense.cli;

import io.github.suvalydey2171.codesense.parser.java.JavaSourceAnalyzer;
import io.github.suvalydey2171.codesense.parser.java.MethodAnalysis;
import io.github.suvalydey2171.codesense.profiler.ProfileReport;
import io.github.suvalydey2171.codesense.profiler.ProfileRequest;
import io.github.suvalydey2171.codesense.profiler.Profiler;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Command-line entry point for the first static analyzer. */
public final class Main {
    private Main() { }

    public static void main(String[] args) {
        if (args.length == 0) {
            usage();
            System.exit(2);
        }
        try {
            switch (args[0]) {
                case "analyze" -> analyze(args);
                case "profile" -> profile(args);
                default -> { usage(); System.exit(2); }
            }
        } catch (Exception exception) {
            System.err.println("Analysis failed: " + exception.getMessage());
            System.exit(1);
        }
    }

    private static void analyze(String[] args) throws Exception {
        if (args.length != 3 || !args[2].startsWith("--method=")) throw new IllegalArgumentException(
                "Usage: codesense analyze <Java-file> --method=<name>");
        String methodName = args[2].substring("--method=".length());
        MethodAnalysis result = new JavaSourceAnalyzer().analyze(Path.of(args[1]), methodName);
        System.out.println("Method: " + result.signature());
        String cost = result.timeCost().isUnknown()
                ? "UNKNOWN"
                : "O(" + (result.timeCost().terms().isEmpty() ? "1" : result.timeCost()) + ")";
        System.out.println("Time:   " + cost);
        System.out.println("Status: " + result.status());
        for (String note : result.notes()) System.out.println("Note:   " + note);
    }

    private static void profile(String[] args) throws Exception {
        Map<String, String> options = options(args);
        ProfileRequest request = new ProfileRequest(required(options, "class"), required(options, "method"),
                Path.of(required(options, "class-path")), parseSizes(required(options, "sizes")),
                integer(options, "parameter", 0), integer(options, "warmups", 2),
                integer(options, "repetitions", 5), integer(options, "timeout", 30),
                Long.parseLong(options.getOrDefault("seed", "2171")));
        Profiler profiler = new Profiler();
        ProfileReport report = profiler.profile(request);
        Path output = Path.of(options.getOrDefault("output", "profile-results.csv"));
        profiler.writeCsv(report, output);
        System.out.println("Method: " + request.className() + "." + request.methodName());
        String fit = report.fit().model().equals("INCONCLUSIVE")
                ? "INCONCLUSIVE (best candidate " + report.fit().bestCandidate() + ")"
                : report.fit().model();
        System.out.println("Timing fit: " + fit + " (normalized squared residual "
                + report.fit().normalizedError() + ")");
        System.out.println("Results: " + output.toAbsolutePath());
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> result = new HashMap<>();
        for (int index = 1; index < args.length; index++) {
            String argument = args[index];
            if (!argument.startsWith("--") || !argument.contains("=")) throw new IllegalArgumentException("Expected --name=value, got " + argument);
            String[] pair = argument.substring(2).split("=", 2);
            if (result.putIfAbsent(pair[0], pair[1]) != null) throw new IllegalArgumentException("Option repeated: --" + pair[0]);
        }
        return result;
    }

    private static String required(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing --" + name + "=...");
        return value;
    }

    private static int integer(Map<String, String> options, String name, int fallback) {
        return Integer.parseInt(options.getOrDefault(name, Integer.toString(fallback)));
    }

    private static java.util.List<Integer> parseSizes(String value) {
        return Arrays.stream(value.split(",")).map(String::trim).map(Integer::parseInt).toList();
    }

    private static void usage() {
        System.err.println("Usage:\n  codesense analyze <Java-file> --method=<name>\n"
                + "  codesense profile --class=<name> --method=<name> --class-path=<dir-or-jar> --sizes=100,500,1000,2000 "
                + "[--parameter=0] [--warmups=2] [--repetitions=5] [--timeout=30] [--seed=2171] [--output=profile-results.csv]");
    }
}
