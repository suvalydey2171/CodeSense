package io.github.suvalydey2171.codesense.cli;

import io.github.suvalydey2171.codesense.parser.java.JavaSourceAnalyzer;
import io.github.suvalydey2171.codesense.parser.java.MethodAnalysis;

import java.nio.file.Path;

/** Command-line entry point for the first static analyzer. */
public final class Main {
    private Main() { }

    public static void main(String[] args) {
        if (args.length != 3 || !args[0].equals("analyze") || !args[2].startsWith("--method=")) {
            System.err.println("Usage: codesense analyze <Java-file> --method=<name>");
            System.exit(2);
        }
        try {
            String methodName = args[2].substring("--method=".length());
            MethodAnalysis result = new JavaSourceAnalyzer().analyze(Path.of(args[1]), methodName);
            System.out.println("Method: " + result.signature());
            String cost = result.timeCost().isUnknown()
                    ? "UNKNOWN"
                    : "O(" + (result.timeCost().terms().isEmpty() ? "1" : result.timeCost()) + ")";
            System.out.println("Time:   " + cost);
            System.out.println("Status: " + result.status());
            for (String note : result.notes()) System.out.println("Note:   " + note);
        } catch (Exception exception) {
            System.err.println("Analysis failed: " + exception.getMessage());
            System.exit(1);
        }
    }
}
