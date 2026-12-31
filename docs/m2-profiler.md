# M2 • Compare source and measurements

Use JDK 25 and PowerShell from the repository root. Profile trusted classes only.
Each worker runs with your local permissions.

```powershell
.\mvnw.cmd -B -pl cli -am package
$cli = 'cli\target\codesense-cli-0.1.0-SNAPSHOT.jar'
New-Item -ItemType Directory -Force target\profile-example | Out-Null
javac -d target\profile-example examples\ProfileTarget.java
java -jar $cli analyze examples\ProfileTarget.java --method=inversions
java -jar $cli profile --class=ProfileTarget --method=inversions --class-path=target\profile-example --sizes=geometric --distribution=random --warmups=3 --repetitions=7 --seed=2171 --output=target\pairs.csv
```

The inner loop visits 0, 1, …, n−1 earlier elements across the outer iterations.
That gives n(n−1)/2 comparisons. Look for roughly four times as many backward
branches when n doubles. Timing can be inconclusive while counts show a clear
quadratic trend. Try `sum` for a linear baseline.

## See why input order matters

```powershell
java -jar $cli analyze examples\ProfileTarget.java --method=isSorted
foreach ($order in 'sorted','reverse','random','equal') {
    java -jar $cli profile --class=ProfileTarget --method=isSorted --class-path=target\profile-example --sizes=1024,2048,4096,8192,16384,32768 --distribution=$order --output="target\scan-$order.csv"
}
```

Sorted and equal inputs require the entire scan. A reverse-sorted array with
a strict decrease at the first pair returns before taking a backward branch.
Zero events do not establish constant runtime.

## Choosing sizes

| Option | Sizes | Typical use |
|---|---|---|
| `--sizes=geometric` | 64, 128, 256, 512, 1024, 2048 | Compare growth as input doubles |
| `--sizes=small` | 10, 12, 14, 16, 18, 20 | Explore expensive methods on small inputs |
| `--sizes=100,300,900,2700` | Your own sequence | Match the method's valid input range |

Run `java -jar $cli --help` to see the options. The CLI prints the selected
sizes before launching the workers.

## Measurement contract

- Select a single declared public method by name. Instance methods need an
  accessible no-argument constructor. Each worker reuses its instance, so use
  stateless methods. Recompile examples after edits.
- Give at least four distinct positive sizes. The profiler sorts them. Set
  `--parameter=0` to scale the first parameter. Other sequences have length
  one and other numeric parameters equal one. Each trial generates fresh data
  outside the measured call with the same seed sequence across modes.
- Supported sequences are int[] and long[] arrays, strings, and ArrayList,
  List or Collection of Integer, Long or String. Numeric scalars accept the
  default random mode and receive the size directly. Use sequence inputs for
  sorted, reverse or equal. Equal means one repeated value within each trial.
- Each size starts separate JVMs for timing, allocation and retained heap,
  sampled heap, and ASM counts. Defaults are two warmups, five trials and
  a 30-second timeout per worker. A timeout stops the sweep.
- Timing includes reflection. MAD is the median absolute deviation.
  Allocation counts bytes allocated on the invoking thread. Retained change
  is a signed heap difference after requesting GC and can be negative.
  Heap samples include the JVM baseline, inputs and sampler overhead. Sampling
  approximately every millisecond can miss short peaks. None of these measures
  is a static auxiliary-space bound or process RSS.
- The agent counts taken backward jumps and ordinary invocation instructions
  in the selected class. It excludes invokedynamic and work inside libraries.
  A branch count is a proxy for loop activity, not a count of all operations.
- The default output is `profile-results.csv`. Choose distinct output paths
  to retain multiple runs. Lines starting with # contain settings and fit
  diagnostics. Remaining rows include medians and semicolon-separated samples.

## Interpreting fits

Each signal uses the largest three quarters of sizes rounded up, keeping at
least four. Each candidate predicts one withheld size at a time using an
intercept and a nonnegative coefficient. CV error is the sum of squared
prediction errors divided by total squared variation about the mean.
Candidates are constant, log n, n, n log n, n², n³ and, for sizes up to 60,
2ⁿ. Use small evenly spaced sizes for exponential targets.

A flat series, variation within twice the aggregate MAD scale, zero slope,
CV error above 0.10 or a close runner-up yields INCONCLUSIVE. A runner-up
is close if its squared error is within 25% of the winner plus the sum of
squared MADs. These thresholds are heuristics. Flat series display zero
error by convention. A candidate shown next to INCONCLUSIVE is diagnostic.

For positive medians, the slope of log(median) against log(size) estimates
the local power. The approximate 95% Student t interval assumes independent
errors with constant variance on that scale. JIT changes and correlated noise
can violate this assumption. A slope near two is consistent with quadratic
growth over the measured range.

Automatic ladder selection, domain-specific adversarial inputs, multi-variable
cross-points and process memory reporting remain open. The [hybrid command](hybrid.md)
compares the independent signals with static analysis.
