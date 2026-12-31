import io.github.suvalydey2171.codesense.cli.HybridReport;
import io.github.suvalydey2171.codesense.parser.java.*;
import io.github.suvalydey2171.codesense.profiler.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;
import java.io.PrintWriter;

/** Reproducible local evaluation. Quick runs share a JVM. Full runs use the CLI's worker isolation. */
public class Evaluate {
    private static volatile Object sink;
    private static final Path ROOT = Path.of("benchmark");
    private static final List<Integer> SIZES = List.of(64, 128, 256, 512, 1024, 2048);

    public static void main(String[] args) throws Exception {
        boolean full = args.length > 0 && args[0].equals("full");
        Path output = Path.of("target", full ? "evaluation-full" : "evaluation");
        Files.createDirectories(output);
        Map<String,String> families = new HashMap<>();
        Set<String> seen = new HashSet<>();
        var analyzer = new JavaSourceAnalyzer(true);
        String source = Files.readString(ROOT.resolve("Workloads.java"));
        String holdout = Files.readString(ROOT.resolve("Holdout.java"));
        try (var scores = new PrintWriter(Files.newBufferedWriter(output.resolve("predictions.csv")));
             var samples = new PrintWriter(Files.newBufferedWriter(output.resolve("timings.csv")))) {
            scores.println("family,split,method,expected,static,empirical,hybrid,confidence,static_ns,profile_ns,expected_abstention,status");
            samples.println("method,size,median_ns,mad_ns");
            var labels = Files.readAllLines(ROOT.resolve("labels.csv"));
            for (String row : labels.subList(1, labels.size())) {
                String[] fields = row.split(",");
                String family = fields[0], split = fields[2], name = fields[3];
                if (!seen.add(name) || !families.computeIfAbsent(family, key -> split).equals(split))
                    throw new IllegalArgumentException("Duplicate method or split leakage: " + name);
                boolean held = split.equals("holdout");
                boolean ordered = family.equals("binary");
                Class<?> owner = held ? Holdout.class : Workloads.class;
                long start = System.nanoTime();
                var analysis = analyzer.analyze(held ? holdout : source, name);
                String predicted = HybridReport.model(analysis);
                long parsed = System.nanoTime();
                List<Integer> sizes = family.equals("triples") ? List.of(12, 24, 48, 96, 144, 192) : SIZES;
                String empirical, branches = "INCONCLUSIVE";
                boolean library = false;
                List<Measurement> measurements;
                if (full) {
                    var request = new ProfileRequest(owner.getName(), name, Path.of("target/bench"), sizes, 0, 3, 7, 30, 2171,
                            ordered ? ProfileRequest.Distribution.SORTED : ProfileRequest.Distribution.RANDOM);
                    var profiler = new Profiler();
                    var report = profiler.profile(request);
                    profiler.writeCsv(report, output.resolve(name + ".csv"));
                    measurements = report.measurements();
                    empirical = report.fit().model();
                    branches = report.branchFit().model();
                    library = report.library().values().stream().anyMatch(ProfileReport.LibrarySample::dominated);
                } else {
                    Method method = Arrays.stream(owner.getDeclaredMethods())
                            .filter(m -> m.getName().equals(name)).findFirst().orElseThrow();
                    measurements = new ArrayList<>();
                    for (int size : sizes) measurements.add(measure(method, size, ordered));
                    empirical = new CurveFitter().fit(measurements).model();
                }
                long elapsed = System.nanoTime() - parsed;
                var decision = HybridReport.reconcile(predicted, empirical, branches, library, false);
                for (var m : measurements) if (m.mode() == MeasurementMode.TIMING)
                    samples.printf("%s,%d,%d,%d%n", name, m.size(), m.median().orElseThrow(), m.medianAbsoluteDeviation().orElseThrow());
                scores.printf("%s,%s,%s,%s,%s,%s,%s,%s,%d,%d,%s,%s%n", family, split, name, fields[4],
                        predicted, empirical, decision.estimate(), decision.confidence(), parsed-start, elapsed, fields[5], analysis.status());
                scores.flush();
            }
        }
        System.out.println(seen.size() + " methods in " + families.size() + " families. Java " + System.getProperty("java.version"));
    }

    private static Measurement measure(Method method, int size, boolean ordered) throws Exception {
        List<Long> times = new ArrayList<>();
        for (int trial = 0; trial < 12; trial++) {
            int[] values = new SplittableRandom(2171L + size + trial).ints(size).toArray();
            if (ordered) Arrays.sort(values);
            Class<?> type = method.getParameterTypes()[0];
            Object arg = type == int.class ? Integer.valueOf(size) : type == int[].class ? values
                    : new ArrayList<>(Arrays.stream(values).boxed().toList());
            long start = System.nanoTime();
            sink = method.invoke(null, arg);
            long elapsed = System.nanoTime() - start;
            if (trial >= 5) times.add(elapsed);
        }
        return Measurement.fromSamples(MeasurementMode.TIMING, size, times, List.of());
    }
}
