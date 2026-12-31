import io.github.suvalydey2171.codesense.cli.HybridReport;
import io.github.suvalydey2171.codesense.profiler.*;
import java.nio.file.*;
import java.io.PrintWriter;
import java.util.*;

/** Compare the original random sweep with sorted input for one variant per array/list family. */
public class DistributionCheck {
    public static void main(String[] args) throws Exception {
        Path folder = Path.of("target/evaluation-full");
        List<String> predictions = Files.readAllLines(folder.resolve("predictions.csv"));
        Set<String> seen = new HashSet<>();
        Profiler profiler = new Profiler();
        try (var out = new PrintWriter(Files.newBufferedWriter(folder.resolve("distribution-check.csv")))) {
            out.println("family,method,distribution,expected,estimate,confidence,timing,branches,library_dominated");
            for (String line : predictions.subList(1, predictions.size())) {
                String[] fields = line.split(",");
                String family = fields[0], name = fields[2];
                if (!seen.add(family) || Set.of("binary", "halve", "split", "mergeWork").contains(family)) continue;
                Path original = folder.resolve(name + ".csv");
                Map<String,String> meta = new HashMap<>();
                for (String setting : Files.readAllLines(original)) {
                    if (!setting.startsWith("# ")) break;
                    String[] pair = setting.substring(2).split("=", 2);
                    meta.put(pair[0], pair[1]);
                }
                if (!"RANDOM".equals(meta.get("distribution"))) throw new IllegalArgumentException(name);
                var sizes = family.equals("triples") ? List.of(12,24,48,96,144,192) : List.of(64,128,256,512,1024,2048);
                var request = new ProfileRequest(meta.get("class"), name, Path.of("target/bench"), sizes,
                        0, 3, 7, 30, 2171, ProfileRequest.Distribution.SORTED);
                var sorted = profiler.profile(request);
                profiler.writeCsv(sorted, folder.resolve(name + "-sorted.csv"));
                boolean dominated = meta.entrySet().stream().anyMatch(e -> e.getKey().startsWith("library_")
                        && e.getValue().contains("dominated=true"));
                record(out, fields, "random", meta.get("timing_fit"), meta.get("back_edges_fit"), dominated);
                record(out, fields, "sorted", sorted.fit().model(), sorted.branchFit().model(),
                        sorted.library().values().stream().anyMatch(ProfileReport.LibrarySample::dominated));
                out.flush();
            }
        }
    }

    private static void record(PrintWriter out, String[] fields, String distribution, String timing,
                               String branches, boolean dominated) {
        var verdict = HybridReport.reconcile(fields[4], timing, branches, dominated, true);
        out.printf("%s,%s,%s,%s,%s,%s,%s,%s,%s%n", fields[0], fields[2], distribution, fields[3],
                verdict.estimate(), verdict.confidence(), timing, branches, dominated);
    }
}
