package io.github.suvalydey2171.codesense.parser.java;

import io.github.suvalydey2171.codesense.core.Cost;
import io.github.suvalydey2171.codesense.core.ir.Block;

import java.util.List;
import java.util.Objects;

/** Static result and translated IR for a Java method. */
public record MethodAnalysis(String methodName, String signature, Cost timeCost,
                             AnalysisStatus status, List<String> notes, Block ir, Cost auxiliarySpace) {
    public MethodAnalysis {
        Objects.requireNonNull(methodName, "methodName");
        Objects.requireNonNull(signature, "signature");
        Objects.requireNonNull(timeCost, "timeCost");
        Objects.requireNonNull(status, "status");
        notes = List.copyOf(Objects.requireNonNull(notes, "notes"));
        Objects.requireNonNull(ir, "ir");
        Objects.requireNonNull(auxiliarySpace, "auxiliarySpace");
    }
}
