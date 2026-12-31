package io.github.suvalydey2171.codesense.cli;

import io.github.suvalydey2171.codesense.parser.java.*;
import io.github.suvalydey2171.codesense.profiler.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Reconcile evidence separately for each sweep. Never replace a worst-case bound with a timing fit. */
public final class HybridReport {
    private HybridReport() { }

    public static String model(MethodAnalysis result) {
        var cost = result.timeCost();
        if (cost.isUnknown()) return "UNKNOWN";
        if (cost.terms().isEmpty()) return "O(1)";
        if (cost.terms().size() != 1) return "MULTIVARIATE";
        var term = cost.terms().getFirst();
        var variables = new HashSet<>(term.variablePowers().keySet());
        variables.addAll(term.logarithmPowers().keySet());
        if (variables.isEmpty()) return "O(1)";
        if (variables.size() != 1) return "MULTIVARIATE";
        var v = variables.iterator().next();
        int p = term.variablePowers().getOrDefault(v, 0);
        int l = term.logarithmPowers().getOrDefault(v, 0);
        String polynomial = p == 0 ? "" : p == 1 ? "n" : "n^" + p;
        String logarithm = l == 0 ? "" : l == 1 ? "log n" : "(log n)^" + l;
        return "O(" + (polynomial + " " + logarithm).trim() + ")";
    }

    public record Verdict(String estimate, String confidence, String reason) { }

    public static Verdict reconcile(String expected, String observed, String branches,
                                    boolean library, boolean coverage) {
        boolean staticKnown = !Set.of("UNKNOWN", "MULTIVARIATE").contains(expected);
        boolean timing = !observed.equals("INCONCLUSIVE");
        boolean counts = !library && !branches.equals("INCONCLUSIVE");
        if (!staticKnown) return new Verdict(timing ? observed : "INCONCLUSIVE",
                timing ? "LOW CONFIDENCE" : "INCONCLUSIVE", "No comparable static bound. Timing describes this sweep only.");
        if (timing && !expected.equals(observed))
            return new Verdict(expected, "LOW CONFIDENCE", "Timing disagrees. Check early exits, input order, JIT and size range.");
        if (counts && !expected.equals(branches))
            return new Verdict(expected, "LOW CONFIDENCE", "Branch growth differs. Calls and early exits can change work per jump.");
        if (!timing && !counts) return new Verdict(expected, "INCONCLUSIVE", "Static estimate only. No reliable growth signal.");
        return new Verdict(expected, timing && counts && coverage ? "STRONG EVIDENCE" : "MODERATE EVIDENCE",
                timing && counts ? "Timing and branch counts agree with the bound."
                        : timing ? "Timing agrees with the bound." : "Branch growth agrees. Timing remains uncertain.");
    }

    static void write(Path output, MethodAnalysis analysis, List<ProfileReport> reports) throws IOException {
        String title = reports.getFirst().className() + "." + analysis.methodName();
        String bound = analysis.timeCost().isUnknown() ? "UNKNOWN" :
                "O(" + (analysis.timeCost().terms().isEmpty() ? "1" : analysis.timeCost()) + ")";
        StringBuilder md = new StringBuilder("# CodeSense · " + title + "\n\n");
        StringBuilder html = new StringBuilder("""
                <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
                <title>CodeSense analysis</title><style>
                body{max-width:960px;margin:4vh auto;padding:0 4%;background:#f4f7fa;color:#183248;font:16px/1.6 system-ui}
                section{background:white;border:1px solid #d6e1ea;border-radius:14px;margin:24px 0;padding:24px}
                h1,h2{line-height:1.2}h2,a{color:#00665f}img{width:100%}p{overflow-wrap:anywhere}
                </style><body><header>CodeSense / Java</header><h1>
                """).append(escape(title)).append("</h1>");
        line(md, html, "Worst-case time " + bound + " · " + analysis.status());
        line(md, html, "Auxiliary space " + (analysis.auxiliarySpace().isUnknown() ? "UNKNOWN" : "O(" + analysis.auxiliarySpace() + ")"));
        for (String note : analysis.notes()) line(md, html, note);
        boolean multiple = reports.stream().map(r -> r.request().distribution()).distinct().count() > 1;
        for (ProfileReport r : reports) {
            var q = r.request();
            String order = q.distribution().name();
            boolean library = r.library().values().stream().anyMatch(ProfileReport.LibrarySample::dominated);
            String expected = analysis.status() == AnalysisStatus.ANALYZED ? model(analysis) : "UNKNOWN";
            // A single sweep cannot establish a multivariate relationship.
            if (analysis.signature().contains(",") || q.scaledParameterIndex() != 0) expected = "MULTIVARIATE";
            Verdict v = reconcile(expected, r.fit().model(), r.branchFit().model(), library,
                    multiple && q.sizes().size() >= 6 && q.repetitions() >= 5);
            String heading = order + " / " + v.confidence();
            System.out.println(heading + " / " + v.estimate() + " / " + v.reason());
            md.append("## ").append(heading).append("\n\n");
            html.append("<section><h2>").append(heading).append("</h2>");
            line(md, html, "Estimate " + v.estimate() + ". " + v.reason());
            line(md, html, "Timing " + r.fit().model() + " (" + r.fit().reason() + "). Backward jumps "
                    + r.branchFit().model() + ". Allocation " + r.allocationFit().model() + ".");
            if (!r.library().isEmpty()) {
                var last = r.library().get(Collections.max(r.library().keySet()));
                line(md, html, (library ? "LIBRARY-DOMINATED on at least one size. " : "")
                        + "Maximum receiver sizes at n=" + Collections.max(r.library().keySet()) + " " + last.receivers()
                        + ". Estimated work per trial " + last.estimatedWork() + " model units. See CSV for all sizes.");
            }
            line(md, html, "Read left to right as input size increases. Each dot is the median of "
                    + q.repetitions() + " calls. Lines connect observations, not a theoretical curve.");
            line(md, html, "Runtime measures elapsed nanoseconds. Lower is faster. Backward jumps measure loop activity in a separate run. The charts use different vertical scales.");
            if (!r.fit().model().equals(r.branchFit().model())) {
                line(md, html, "The signals differ. Runtime also includes work per iteration, JVM optimization and measurement noise. Jumps omit work inside library calls.");
            }
            for (MeasurementMode mode : List.of(MeasurementMode.TIMING, MeasurementMode.COUNTS)) {
                List<Measurement> rows = r.measurements().stream().filter(m -> m.mode() == mode).toList();
                if (rows.isEmpty()) continue;
                boolean timing = mode == MeasurementMode.TIMING;
                String plot = order + (timing ? ".svg" : "-branches.svg");
                String label = timing ? "Median runtime (ns)" : "Median backward jumps (count)";
                Files.writeString(output.resolve(plot), plot(rows, label, timing ? "#007b73" : "#4b52ab"));
                md.append("![").append(label).append("](").append(plot).append(")\n\n");
                html.append("<img alt='").append(label).append(" versus input size' src='").append(plot).append("'>");
            }
            measurements(md, html, r);
            md.append("[Raw samples](").append(order).append(".csv)\n\n");
            html.append("<a href='").append(order).append(".csv'>Raw samples</a>");
            line(md, html, "Parameter " + q.scaledParameterIndex() + " · sizes " + q.sizes() + " · seed " + q.seed()
                    + " · warmups " + q.warmups() + " · trials " + q.repetitions() + " · JDK " + r.javaVersion() + " · " + r.os());
            html.append("</section>");
        }
        line(md, html, "Confidence is heuristic. Backward jumps omit library internals. Allocated bytes do not measure auxiliary space.");
        Files.writeString(output.resolve("report.md"), md);
        Files.writeString(output.resolve("index.html"), html.append("</body></html>"));
    }

    private static void line(StringBuilder md, StringBuilder html, String text) {
        md.append(escape(text)).append("\n\n");
        html.append("<p>").append(escape(text)).append("</p>");
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void measurements(StringBuilder md, StringBuilder html, ProfileReport report) {
        Map<Integer, Long> jumps = new HashMap<>();
        for (var m : report.measurements()) {
            if (m.mode() == MeasurementMode.COUNTS) jumps.put(m.size(), m.median().orElseThrow());
        }
        md.append("| Input n | Median ns | MAD ns | Backward jumps |\n|---:|---:|---:|---:|\n");
        html.append("<table style='width:100%;text-align:right'><thead><tr><th>Input n</th><th>Median ns</th><th>MAD ns</th><th>Backward jumps</th></tr></thead><tbody>");
        for (var m : report.measurements()) {
            if (m.mode() != MeasurementMode.TIMING) continue;
            String[] cells = {Integer.toString(m.size()), Long.toString(m.median().orElseThrow()),
                    Long.toString(m.medianAbsoluteDeviation().orElseThrow()), Objects.toString(jumps.get(m.size()), "-")};
            md.append("| ").append(String.join(" | ", cells)).append(" |\n");
            html.append("<tr><td>").append(String.join("</td><td>", cells)).append("</td></tr>");
        }
        html.append("</tbody></table>");
        md.append("\n");
        line(md, html, "MAD is the median absolute deviation. A large MAD relative to the median means individual timings varied widely.");
    }

    private static String plot(List<Measurement> rows, String label, String color) {
        double max = Math.max(1, rows.stream().mapToLong(m -> m.median().orElseThrow()).max().orElseThrow());
        int n = rows.getLast().size();
        StringJoiner points = new StringJoiner(" ");
        StringBuilder marks = new StringBuilder();
        double previous = 75;
        for (var m : rows) {
            double x = 100 + 640.0 * m.size() / n;
            long value = m.median().orElseThrow();
            double y = 240 - 190.0 * value / max;
            points.add(x + "," + y);
            marks.append("<circle cx='").append(x).append("' cy='").append(y)
                    .append("' r='5'><title>n=").append(m.size()).append(", ").append(value).append("</title></circle>");
            if (m.size() == n || (x - previous >= 60 && x < 680)) {
                marks.append("<text fill='#183248' x='").append(x).append("' y='263' text-anchor='middle'>")
                        .append(m.size()).append("</text>");
                previous = x;
            }
        }
        return String.format(Locale.ROOT, """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 800 300">
                <g font-family="sans-serif" fill="#183248"><text x="100" y="24">%s</text>
                <text x="95" y="55" text-anchor="end">%.0f</text><text x="80" y="258">0</text>
                <text x="420" y="290" text-anchor="middle">Input size n</text></g>
                <path d="M100 50V240H740" fill="none" stroke="#8196a4"/>
                <polyline points="%s" stroke="%s" stroke-width="3" fill="none"/>
                <g font-family="sans-serif" fill="%s">%s</g></svg>
                """, label, max, points, color, color, marks);
    }
}
