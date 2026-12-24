package io.github.suvalydey2171.codesense.parser.java;

import io.github.suvalydey2171.codesense.core.ir.Loop;
import io.github.suvalydey2171.codesense.core.ir.Call;
import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaSourceAnalyzerTest {
    private final JavaSourceAnalyzer analyzer = new JavaSourceAnalyzer();

    @Test
    void analyzesLinearForLoopAndBuildsLoopIr() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n) { for (int i = 0; i < n; i++) { int x = i; } } }", "work");

        assertEquals("n", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
        assertTrue(result.ir().statements().getFirst() instanceof Loop);
        assertTrue(((Loop) result.ir().statements().getFirst()).bound().isPresent());
    }

    @Test
    void multipliesIndependentNestedLoops() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n, int m) { for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) { int x = i + j; } } }", "work");

        assertEquals("m * n", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
    }

    @Test
    void conservativelyModelsDependentNestedBounds() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n) { for (int i=0;i<n;i++) for (int j=0;j<i;j++) {} } }", "work");

        assertEquals("n^2", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
    }

    @Test
    void recognizesMultiplicativeLoopAsLogarithmic() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n) { for (int i = 1; i < n; i *= 2) { int x = i; } } }", "work");

        assertEquals("log(n)", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
    }

    @Test
    void positiveConstantStepKeepsTheSameBigOClass() {
        MethodAnalysis result = analyzer.analyze(
                "class Example { void work(int n) { for (int i=0; i<n; i+=2) {} } }", "work");

        assertEquals("n", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
    }

    @Test
    void unknownForLoopStartIsNotAcceptedAsAProvenBound() {
        MethodAnalysis result = analyzer.analyze(
                "class Example { void work(int n, int start) { for (int i=start; i<n; i++) {} } }", "work");

        assertTrue(result.timeCost().isUnknown());
        assertEquals(AnalysisStatus.PARTIAL, result.status());
    }

    @Test
    void conditionalUsesTheMoreExpensiveBranch() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n) { if (n > 0) { for (int i=0;i<n;i++) {} } else {} } }", "work");

        assertEquals("n", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
    }

    @Test
    void unresolvedCallsAndLoopBoundsAreReportedAsPartial() {
        MethodAnalysis call = analyzer.analyze("class Example { void work(int n) { helper(n); } void helper(int n) {} }", "work");
        MethodAnalysis loop = analyzer.analyze("class Example { void work(int n) { for (int i=0; i<n; i*=2) {} } }", "work");

        assertTrue(call.timeCost().isUnknown());
        assertEquals(AnalysisStatus.UNKNOWN, call.status());
        assertEquals("helper", ((Call) call.ir().statements().getFirst()).target());
        assertEquals(AnalysisStatus.PARTIAL, loop.status());
        assertTrue(loop.notes().getFirst().contains("starts at zero"));
    }

    @Test
    void arrayLengthUsesTheArrayParameterAsItsDimension() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int[] values) { for (int i=0; i<values.length; i++) {} } }", "work");

        assertEquals("values", result.timeCost().toString());
    }

    @Test
    void composesMultiplicationInsideTheLoopBound() {
        MethodAnalysis result = analyzer.analyze(
                "class Example { void work(int[] values) { for (int i=0; i<values.length * values.length; i++) {} } }",
                "work");

        assertEquals("values^2", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
    }

    @Test
    void usesCompoundOuterBoundForDependentInnerLoop() {
        MethodAnalysis result = analyzer.analyze(
                "class Example { void work(int n) { for (int i=0; i<n*n; i++) for (int j=0; j<i; j++) {} } }",
                "work");

        assertEquals("n^4", result.timeCost().toString());
        assertEquals(AnalysisStatus.ANALYZED, result.status());
    }

    @Test
    void whileLoopWithoutProvenInitialValueStaysPartial() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n) { int i=0; while (i<n) { i++; } } }", "work");

        assertTrue(result.timeCost().isUnknown());
        assertEquals(AnalysisStatus.PARTIAL, result.status());
    }

    @Test
    void recordsLoopHeaderAndEarlyExit() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n) { for (int i=0;i<n;i++) { if (i==3) break; } } }", "work");
        Loop loop = (Loop) result.ir().statements().getFirst();

        assertTrue(loop.hasEarlyExit());
        assertTrue(loop.header().isPresent());
        assertEquals("i", loop.header().orElseThrow().inductionVariable());
    }

    @Test
    void breakInInnerLoopDoesNotMarkOuterLoopAsEarlyExit() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int n, int m) { for (int i=0;i<n;i++) { for (int j=0;j<m;j++) { break; } } } }", "work");
        Loop outer = (Loop) result.ir().statements().getFirst();
        Loop inner = (Loop) outer.body().statements().getFirst();

        assertFalse(outer.hasEarlyExit());
        assertTrue(inner.hasEarlyExit());
    }

    @Test
    void enhancedForLoopIsNotReportedAsConstantTime() {
        MethodAnalysis result = analyzer.analyze("class Example { void work(int[] values) { for (int value : values) {} } }", "work");

        assertTrue(result.timeCost().isUnknown());
        assertEquals(AnalysisStatus.PARTIAL, result.status());
    }

    @Test
    void unresolvedCallsInReturnsAndConditionsStayUnknown() {
        MethodAnalysis returned = analyzer.analyze("class Example { int work() { return helper(); } int helper() { return 1; } }", "work");
        MethodAnalysis condition = analyzer.analyze("class Example { void work() { if (check()) {} } boolean check() { return true; } }", "work");

        assertTrue(returned.timeCost().isUnknown());
        assertTrue(condition.timeCost().isUnknown());
    }

    @Test
    void rejectsMissingAndAmbiguousMethods() {
        assertThrows(IllegalArgumentException.class,
                () -> analyzer.analyze("class Example { void work() {} }", "absent"));
        assertThrows(IllegalArgumentException.class,
                () -> analyzer.analyze("class Example { void work() {} void work(int n) {} }", "work"));
    }
}
