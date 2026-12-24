# M2 Empirical Profiler

Build the CLI and a small target class, then profile a one-dimensional size
ladder from the repository root:

```powershell
.\mvnw.cmd -B -pl cli -am package
New-Item -ItemType Directory -Force target\profile-example | Out-Null
javac -d target\profile-example examples\ProfileTarget.java
java -jar cli\target\codesense-cli-0.1.0-SNAPSHOT.jar profile --class=ProfileTarget --method=sum --class-path=target\profile-example --sizes=10000,20000,40000,80000 --parameter=0 --warmups=3 --repetitions=7 --timeout=30 --seed=2171 --output=profile-results.csv
```

Each size is measured in a fresh child JVM. Timing and memory use separate child
processes. Target inputs are generated before the measured call and regenerated
for every warm-up and trial, so a mutating method does not receive an already
processed input. The current generators support `int[]`, `long[]`, `String`,
`List`/`Collection`, and common scalar numeric parameters. Parameter index 0 is
scaled by default; other arguments receive small fixed values. The seed is
recorded and determines reproducible generated values.

The memory run records per-thread allocated bytes and a retained-heap delta
after a requested GC. The separate counts run uses an ASM Java agent to count taken backward
branches and method invocations in the selected class. Both memory readings are
approximate: the retained delta includes objects left reachable after invocation,
while allocation includes reflective invocation overhead.
The timing run reports the median and median absolute deviation. A small least
squares pass compares O(1), O(log n), O(n), O(n log n), and O(n²) against the
timing medians. If its normalized squared residual is greater than 0.001, the
report marks the fit INCONCLUSIVE and retains the best candidate for review.
Even a conclusive fit is an empirical hint, not a proof.

This profiler slice does not yet support input distributions beyond deterministic
random values, generate arbitrary object graphs, or isolate untrusted programs.
The call counter counts ordinary bytecode invocations emitted in the selected
class; invokedynamic calls and calls made inside external library classes are
not included. Profile only code you trust. The output CSV includes raw samples
and basic JVM/OS metadata.
