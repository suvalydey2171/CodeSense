package io.github.suvalydey2171.codesense.cli;

import io.github.suvalydey2171.codesense.parser.java.JavaSourceAnalyzer;
import io.github.suvalydey2171.codesense.parser.java.MethodAnalysis;
import io.github.suvalydey2171.codesense.profiler.ProfileReport;
import io.github.suvalydey2171.codesense.profiler.ProfileRequest;
import io.github.suvalydey2171.codesense.profiler.Profiler;

import io.github.suvalydey2171.codesense.profiler.CurveFitter;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Command-line entry point for static analysis and profiling. */
public final class Main {
    private Main() { }

    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--help")) {
            usage();
            return;
        }
        if (args.length == 0) {
            usage();
            System.exit(2);
        }
        try {
            switch (args[0]) {
                case "analyze" -> analyze(args);
                case "profile" -> profile(args);
                case "hybrid" -> hybrid(args);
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
        MethodAnalysis result = new JavaSourceAnalyzer(true).analyze(Path.of(args[1]), methodName);
        System.out.println("Method: " + result.signature());
        String cost = result.timeCost().isUnknown()
                ? "UNKNOWN"
                : "O(" + (result.timeCost().terms().isEmpty() ? "1" : result.timeCost()) + ")";
        System.out.println("Time:   " + cost);
        System.out.println("Auxiliary space: " + (result.auxiliarySpace().isUnknown() ? "UNKNOWN" : "O(" + result.auxiliarySpace() + ")"));
        System.out.println("Status: " + result.status());
        for (String note : result.notes()) System.out.println("Note:   " + note);
    }

    private static ProfileRequest request(Map<String, String> options) {
        return new ProfileRequest(required(options, "class"), required(options, "method"),
                Path.of(required(options, "class-path")), parseSizes(required(options, "sizes")),
                integer(options, "parameter", 0), integer(options, "warmups", 2),
                integer(options, "repetitions", 5), integer(options, "timeout", 30),
                Long.parseLong(options.getOrDefault("seed", "2171")),
                distribution(options.getOrDefault("distribution", "random")));
    }

    private static void hybrid(String[] args) throws Exception {
        if (args.length < 3) throw new IllegalArgumentException("Provide a trusted Java source path and --method");
        Map<String, String> options = options(Arrays.copyOfRange(args, 1, args.length));
        Path source = Path.of(args[1]);
        String method = required(options, "method");
        MethodAnalysis analysis = new JavaSourceAnalyzer(true).analyze(source, method);
        Path output = Path.of(options.getOrDefault("output", "target/codesense-report"));
        if (options.containsKey("class-path")) throw new IllegalArgumentException("Hybrid compiles the supplied source");
        Files.createDirectories(output);
        Path classes = Files.createTempDirectory(output, "classes-");
        var compiler = javax.tools.ToolProvider.getSystemJavaCompiler();
        if (compiler == null || compiler.run(null, null, null, "-proc:none", "-encoding", "UTF-8",
                "-d", classes.toString(), source.toString()) != 0) throw new IllegalArgumentException("Compilation failed. Use JDK 25.");
        options.put("class-path", classes.toString());
        options.putIfAbsent("class", source.getFileName().toString().replaceFirst("[.]java$", ""));
        options.putIfAbsent("sizes", "geometric");
        String distributions = options.getOrDefault("distribution", "random");
        var reports = new java.util.ArrayList<ProfileReport>();
        Profiler profiler = new Profiler();
        for (String order : distributions.split(",", -1)) {
            options.put("distribution", order.trim());
            ProfileRequest request = request(options);
            System.out.println("Measuring " + request.distribution() + " " + request.sizes());
            ProfileReport report = profiler.profile(request);
            profiler.writeCsv(report, output.resolve(request.distribution().name() + ".csv"));
            reports.add(report);
        }
        HybridReport.write(output, analysis, reports);
        System.out.println(output.resolve("index.html").toAbsolutePath());
    }

    private static void profile(String[] args) throws Exception {
        Map<String, String> options = options(args);
        ProfileRequest request = request(options);
        System.out.printf("Profiling %s.%s at sizes %s (%s)%n",
                request.className(), request.methodName(), request.sizes(), request.distribution());
        Profiler profiler = new Profiler();
        ProfileReport report = profiler.profile(request);
        Path output = Path.of(options.getOrDefault("output", "profile-results.csv"));
        profiler.writeCsv(report, output);
        System.out.println("Method: " + request.className() + "." + request.methodName());
        System.out.printf("Parameter %d | %s | %d warmups | %d trials | seed %d%n",
                request.scaledParameterIndex(), request.distribution(), request.warmups(),
                request.repetitions(), request.seed());
        System.out.printf("%10s %10s %14s %14s %14s%n", "Size", "Mode", "Median", "MAD", "Secondary");
        for (var row : report.measurements()) {
            System.out.printf("%10d %10s %14d %14d %14s%n", row.size(), row.mode(), row.median().orElseThrow(),
                    row.medianAbsoluteDeviation().orElseThrow(),
                    row.auxiliaryMedian().isPresent() ? row.auxiliaryMedian().getAsLong() : "-");
        }
        System.out.println("Timing in ns | Memory in bytes (allocated, retained delta) | Heap in bytes (sampled peak, baseline) | Counts (back edges, calls)");
        System.out.println("Fits use " + report.fit().sizeCount() + " sizes starting at " + report.fit().firstSize());
        printFit("Timing", report.fit());
        printFit("Back edges", report.branchFit());
        printFit("Allocation", report.allocationFit());
        report.library().forEach((size, sample) -> System.out.println("Library at " + size + " " + sample));
        System.out.println("Results: " + output.toAbsolutePath());
    }

    private static void printFit(String signal, CurveFitter.Fit fit) {
        System.out.printf(java.util.Locale.ROOT, "%s fit: %s (candidate %s, CV error %.4g, %s)%n",
                signal, fit.model(), fit.bestCandidate(), fit.normalizedError(), fit.reason());
        fit.slope().ifPresent(slope -> System.out.printf(java.util.Locale.ROOT,
                "  Log-log slope %.3f (approx. 95%% interval %.3f to %.3f)%n",
                slope.estimate(), slope.estimate() - slope.margin(), slope.estimate() + slope.margin()));
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> result = new HashMap<>();
        for (int index = 1; index < args.length; index++) {
            String argument = args[index];
            if (!argument.startsWith("--") || !argument.contains("=")) throw new IllegalArgumentException("Expected --name=value, got " + argument);
            String[] pair = argument.substring(2).split("=", 2);
            if (!java.util.Set.of("class", "method", "class-path", "sizes", "parameter", "warmups",
                    "repetitions", "timeout", "seed", "output", "distribution").contains(pair[0]))
                throw new IllegalArgumentException("Unknown option: --" + pair[0]);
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

    private static ProfileRequest.Distribution distribution(String value) {
        try {
            return ProfileRequest.Distribution.valueOf(value.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Choose --distribution=random, sorted, reverse or equal");
        }
    }

    private static java.util.List<Integer> parseSizes(String value) {
        if (value.equals("geometric")) return java.util.List.of(64, 128, 256, 512, 1024, 2048);
        if (value.equals("small")) return java.util.List.of(10, 12, 14, 16, 18, 20);
        try {
            return Arrays.stream(value.split(",", -1)).map(String::trim).map(Integer::parseInt).toList();
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Use --sizes=geometric, --sizes=small or a list such as --sizes=10,20,40,80");
        }
    }

    private static void usage() {
        System.err.println("Usage:\n  codesense analyze <Java-file> --method=<name>\n"
                + "  codesense hybrid <trusted-Java-file> --method=<name> [--distribution=random,sorted] [--output=target/codesense-report]\n"
                + "  codesense profile --class=<name> --method=<name> --class-path=<dir-or-jar> --sizes=<geometric|small|10,20,40,80> "
                + "[--distribution=random|sorted|reverse|equal] [--parameter=0] [--warmups=2] [--repetitions=5] [--timeout=30] [--seed=2171] [--output=profile-results.csv]");
    }
}
