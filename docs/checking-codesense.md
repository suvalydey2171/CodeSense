# Checking CodeSense from a fresh PowerShell window

Open PowerShell in the repository root, the folder containing mvnw.cmd and pom.xml.

## 1. Build and run the existing tests

```powershell
java -version
javac -version
.\mvnw.cmd -B verify
$cli = 'cli\target\codesense-cli-0.1.0-SNAPSHOT.jar'
java -jar $cli --help
python -m unittest scripts.test_python_ir_spike
python benchmark/check_reference.py benchmark/reference-full
```

Use JDK 25. Maven compiles core, parser-java, profiler and cli, runs JUnit
and packages the executable JAR. Check for BUILD SUCCESS. Python checks the
experimental adapter and saved benchmark tables separately. The reference
check reads existing data and does not rerun profiling. Maven clean removes
generated reports under target. Run verify alone to preserve them.

## 2. Check whether the search returns the right answer

```powershell
javac -d target/review examples/SearchExample.java examples/SearchExampleCheck.java
java -cp target/review SearchExampleCheck
java -jar $cli analyze examples/SearchExample.java --method=search
```

Expect "All 11 searches passed." The checks cover every index, a missing
target, an empty array and the first of two duplicate values. Recompile after
edits. The original doubling search visited only indexes 1, 2 and 4 for an
eight-element array. The corrected search visits every index until it finds
a match. Worst-case time is linear and auxiliary space is constant. For a
squared logarithm demonstration, use squaredLog below.

## 3. Check the analyzer against known answers

```powershell
foreach ($method in 'constant','stride','mixed','squaredLog','stuck','labeledScan','reassigned','buildString') {
    java -jar $cli analyze examples/ComplexityExamples.java --method=$method
}
```

These commands only read source. Never execute or profile stuck on a nonempty
array. It doubles zero forever. The table uses n for array length or the
original integer parameter.

| Method | Expected time | Observed result | Explanation |
|---|---|---|---|
| constant | O(1) | O(1) | Reading array length is constant work. |
| stride | O(n) | O(a) | A step of two visits about half the elements. |
| mixed | O(n log n) | O(a * log(a)) | One doubling loop per element. |
| squaredLog | O((log n)²) | O((log(a))^2) | Two independent doubling loops. |
| stuck | No finite bound | UNKNOWN, PARTIAL | The update cannot advance the counter. |
| labeledScan | O(n) | O(a) | The label wraps a linear scan. |
| reassigned | O(n²) | O(n^2) | n = n * n changes the limit. Assume no overflow. |
| buildString | O(n²) copying work | O(n^2) | Each new immutable string copies the prior prefix. Peak temporary storage is linear. |

For additional examples run the following commands.

```powershell
foreach ($method in 'prefixSum','repeatedSum','split','stack','fibonacci','membership') {
    java -jar $cli analyze examples/HybridExamples.java --method=$method
}
```

Expect linear scratch space in prefixSum, quadratic time in repeatedSum,
linearithmic time and logarithmic stack depth in split, and linear amortized
time in stack. Fibonacci requires a cache of n+1 entries initialized to -1.
Use static analysis for that example. Membership should emit LIST_SCAN.

## 4. Check actual growth

```powershell
java -jar $cli hybrid examples/ComplexityExamples.java --method=mixed --sizes=64,128,256,512,1024,2048 --output=target/review-mixed
Invoke-Item target/review-mixed/index.html
Get-Content target/review-mixed/RANDOM.csv | Select-String '^COUNTS|^# .*_fit='
```

Hybrid compiles the supplied trusted source. For each size it starts separate
JVMs for timing, allocation and retained heap, sampled heap, and ASM event
counts. Each mode receives the same sequence of freshly generated inputs.
The default is two warmups and five measured calls per size and mode.
The CSV stores raw trials, medians and median absolute deviation (MAD).

### Reading both graphs

Both horizontal axes show input size. Each dot represents the median of the
measured calls for that size. The vertical axis of the first chart is elapsed
time in nanoseconds. The second shows backward jumps in the compiled method.
The lines simply join the observations. Neither line is a predicted curve.
Read the table below them for exact values. MAD describes the spread of the
individual timings around the median. Different machines can give different
timing fits even when they agree on every jump count.

For the compiled mixed example, n=64 yielded 64 × (6 + 1) = 448 backward
jumps. Each outer iteration triggers six inner jumps and one outer jump.
At n=2048 the recorded count was 2048 × 12 = 24576. Counts depend on bytecode.
The fitter compares predictions at sizes left out of each regression. Close,
flat or noisy results can be INCONCLUSIVE. The reconciler keeps a known
static bound and grades the evidence for it. Read the timing fit separately
from the count fit and the confidence label.

For a longer timing run use the same command with
`--warmups=10 --repetitions=15 --sizes=4096,8192,16384,32768,65536,131072`
instead of the short size list. Use a different output folder for comparison.

## 5. Change input order without changing the algorithm

```powershell
java -jar $cli hybrid examples/ProfileTarget.java --method=isSorted --distribution=sorted,reverse --sizes=geometric --output=target/review-order
Invoke-Item target/review-order/index.html
```

The static worst case is linear. A sorted array needs a full scan. A strictly
decreasing array returns on the first comparison. Look at the COUNTS rows in
SORTED.csv and REVERSE.csv. A zero branch count can mean the return preceded
the first backward jump. It does not imply zero work.

For project internals see [static analysis](m1-static-analyzer.md),
[measurement and fitting](m2-profiler.md) and [hybrid reporting](hybrid.md).
