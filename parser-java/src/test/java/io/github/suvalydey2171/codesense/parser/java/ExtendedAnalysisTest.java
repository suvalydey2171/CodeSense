package io.github.suvalydey2171.codesense.parser.java;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExtendedAnalysisTest {
    private MethodAnalysis analyze(String methods) {
        return new JavaSourceAnalyzer(true).analyze("class Sample {" + methods + "}", "work");
    }

    @Test
    void labeledLoopKeepsItsBoundAndEarlyExit() {
        var result = analyze("void work(int[] a){scan: for(int i=0;i<a.length;i++) if(a[i]==0)break scan;}");
        assertEquals("a", result.timeCost().toString());
        var loop = (io.github.suvalydey2171.codesense.core.ir.Loop) result.ir().statements().getFirst();
        assertTrue(loop.hasEarlyExit());
    }

    @Test
    void reassignmentUsesTheOriginalDimension() {
        for (String update : new String[]{"n=n*n;", "n*=n;"}) {
            var result = analyze("int work(int n){" + update + "int s=0;for(int i=0;i<n;i++)s++;return s;}");
            assertEquals("n^2", result.timeCost().toString());
            assertEquals(AnalysisStatus.ANALYZED, result.status());
        }
        assertEquals("m", analyze("void work(int n,int m){n=m;for(int i=0;i<n;i++){} }").timeCost().toString());
        assertTrue(analyze("void work(int n){if(n>5)n*=n;for(int i=0;i<n;i++){} }").timeCost().isUnknown());
    }

    @Test
    void growingStringCopiesPrefixesInBothSpellings() {
        for (String step : new String[]{"s+=\"x\";", "s=s+\"x\";"}) {
            var result = analyze("String work(int n){String s=\"\";for(int i=0;i<n;i++){" + step + "}return s;}");
            assertEquals("n^2", result.timeCost().toString());
            assertEquals("n", result.auxiliarySpace().toString());
            assertTrue(result.notes().stream().anyMatch(n -> n.startsWith("STRING_COPY")));
        }
        assertTrue(analyze("String work(int n){String s=\"x\";for(int i=0;i<n;i++)s=s+s;return s;}").timeCost().isUnknown());
    }

    @Test
    void composesHelperTimeAndSpace() {
        var result = analyze("""
                int helper(int[] a) { int[] b = new int[a.length]; return b.length; }
                void work(int[] data) { for(int i=0;i<data.length;i++) helper(data); }
                """);
        assertEquals("data^2", result.timeCost().toString());
        assertEquals("data", result.auxiliarySpace().toString());
        assertTrue(result.notes().stream().anyMatch(n -> n.contains("work -> helper")));
    }

    @Test
    void mutualRecursionStopsAtCycle() {
        assertTrue(analyze("int work(int n){return f(n);} int f(int x){return work(x);}").timeCost().isUnknown());
    }

    @Test
    void recognizesArrayIterationAndMonotoneWhile() {
        assertEquals("data", analyze("void work(int[] data){for(int x:data){}}").timeCost().toString());
        assertEquals("n", analyze("void work(int n){int i=0;while(i<n){i+=2;}}").timeCost().toString());
        assertTrue(analyze("void work(int n){int i=0;while(i<n){i=0;i++;}}").timeCost().isUnknown());
        assertTrue(analyze("void work(int n){int i=0;while(i<n){if(i==1) continue;i++;}}").timeCost().isUnknown());
    }

    @Test
    void distinguishesRecursiveWorkFromStackDepth() {
        var result = analyze("""
                int work(int n) {
                    if(n<=1){return n;}
                    int s=0;
                    for(int i=0;i<n;i++) s+=i;
                    return s+work(n/2)+work(n/2);
                }
                """);
        assertEquals("n * log(n)", result.timeCost().toString());
        assertEquals("log(n)", result.auxiliarySpace().toString());
        assertTrue(analyze("int work(int n){return work(n/2);}").timeCost().isUnknown());
    }

    @Test
    void requiresConsistentMemoizationKey() {
        String method = """
                int work(int n,int[] memo) {
                    if(n<=1)return n;
                    if(memo[n]!=-1)return memo[n];
                    return memo[n]=work(n-1,memo)+work(n-2,memo);
                }
                """;
        assertEquals("n", analyze(method).timeCost().toString());
        assertTrue(analyze(method.replace("memo[n]=", "memo[0]=")).timeCost().isUnknown());
    }

    @Test
    void recognizesOnlyNonResettingWindow() {
        String method = "int work(int[] a){int l=0;for(int r=0;r<a.length;r++){while(l<r && a[l]>a[r]){l++;}}return l;}";
        assertEquals("a", analyze(method).timeCost().toString());
        assertTrue(analyze(method.replace("while", "l=0;while")).timeCost().isUnknown());
    }

    @Test
    void modelsRepeatedMembershipAndReportsReviewHint() {
        var result = analyze("void work(java.util.ArrayList<Integer> a){for(int i=0;i<a.size();i++)a.contains(i);}");
        assertEquals("a^2", result.timeCost().toString());
        assertTrue(result.notes().stream().anyMatch(n -> n.startsWith("LIST_SCAN")));
    }

    @Test
    void distinguishesScratchBuffersAndUncertainLifetimes() {
        var grid = analyze("int work(int n,int m){int[][] a=new int[n][m];return a.length;}");
        assertEquals("m * n", grid.auxiliarySpace().toString());
        assertEquals("m * n", grid.timeCost().toString());
        assertTrue(analyze("int[] work(int n){return new int[n];}").auxiliarySpace().isUnknown());
        assertTrue(analyze("int[] work(int n){int[] a=new int[n];return a;}").auxiliarySpace().isUnknown());
        assertTrue(analyze("void work(int n){for(int i=0;i<n;i++){int[] a=new int[n];}}").auxiliarySpace().isUnknown());
    }

    @Test
    void warnsAboutRepeatedCopiesAndSortsOnlyInsideLoops() {
        var copies = analyze("String work(int n){String s=\"\"; for(int i=0;i<n;i++) s+=i;return s;}");
        assertTrue(copies.timeCost().isUnknown());
        assertTrue(copies.notes().stream().anyMatch(n -> n.startsWith("STRING_COPY")));
        var sorts = analyze("void work(int[] a){for(int i=0;i<a.length;i++) Arrays.sort(a);}");
        assertEquals("a^2 * log(a)", sorts.timeCost().toString());
        assertTrue(sorts.notes().stream().anyMatch(n -> n.startsWith("REPEAT_SORT")));
        var once = analyze("void work(int[] a){Arrays.sort(a);}");
        assertFalse(once.notes().stream().anyMatch(n -> n.startsWith("REPEAT_SORT")));
    }

    @Test
    void recognizesStackAndConvergingPointers() {
        var stack = analyze("""
                int work(int[] x) {
                    Deque<Integer> s = new ArrayDeque<>();
                    for(int i=0;i<x.length;i++){
                        while(!s.isEmpty() && s.peek()>x[i]) { s.pop(); }
                        s.push(x[i]);
                    }
                    return s.size();
                }
                """);
        assertEquals("x", stack.timeCost().toString());
        assertEquals("x", stack.auxiliarySpace().toString());
        var pointers = analyze("int work(int[] a){int i=0;int j=a.length-1;while(i<j){if(a[i]<a[j]){i++;}else{j--;}}return i;}");
        assertEquals("a", pointers.timeCost().toString());
        assertEquals("1", pointers.auxiliarySpace().toString());
    }
}
