# M3 and M4 · Java CLI preview

Use JDK 25. The hybrid command compiles and runs trusted code with your user
permissions. It supports a self-contained Java file with a public class and
a uniquely named public method. Use the fully qualified class name with
`--class` for packaged sources. Choose a new output directory for each run.

```powershell
.\mvnw.cmd -q -DskipTests package
$cli = 'cli/target/codesense-cli-0.1.0-SNAPSHOT.jar'
java -jar $cli analyze examples/HybridExamples.java --method=repeatedSum
java -jar $cli hybrid examples/HybridExamples.java --method=membership --distribution=random,sorted --output=target/membership
java -jar $cli hybrid examples/ProfileTarget.java --method=isSorted --distribution=sorted,reverse --output=target/order
Invoke-Item target/order/index.html
```

The output directory contains an HTML page, a Markdown report, a CSV and
runtime and backward-jump SVGs for each distribution, and compiler output under classes-*.
Keep the plots and CSV files alongside the reports. The [profiler guide](m2-profiler.md)
explains sizes, seeds, measurement units and timeouts.

## How to read a report

1. Start with the worst-case source bound. The CLI uses the extended analyzer.
   The no-argument JavaSourceAnalyzer constructor retains the original M1 behavior.
2. Compare the observed timing and backward jumps for each distribution.
   A sorted array makes isSorted scan the entire array. Reverse order often
   ends the scan before a single backward jump.
3. Look for library calls. A loop may have linear jump counts despite doing
   a linear scan on each iteration. The membership example demonstrates this.
4. Inspect the confidence and raw samples. The graph uses linear axes and
   shows median nanoseconds per invocation, including reflection. The second
   graph uses a separate count axis. See [the testing walkthrough](checking-codesense.md)
   for a worked example and the matching measurement table.

The report keeps the known source bound during disagreements. When the
source is unknown or unsuitable for a single-variable comparison, a timing
fit can supply a low-confidence observation. Multiple parameters disable
direct comparison. A conflicting usable signal gives low confidence.
Agreement on one signal gives moderate evidence. Strong evidence requires
both signals, six or more sizes, five or more trials and multiple distributions
in the run. These are per-distribution heuristics. No usable signal yields
inconclusive confidence even when the static bound is available.

## Analysis scope

- Same-class calls without a qualifier or with this use a per-analysis cache.
  Notes show reachable call edges and summaries. Argument substitution accepts
  single monomials. Ambiguous dispatch, mutual recursion and unresolved calls
  can prevent inference.
- Direct recursion supports a leading base return at n <= 1 or n < 2, one
  decrement call or one/two half-size calls, and an optional canonical linear
  combine loop. Zero base cases are also recognized. A two-argument Fibonacci
  pattern with a shared array and matching -1 sentinel guard and write uses
  linear time and stack space. Other indexed cache guards produce hints.
  Use `analyze` for the fibonacci example because the generic profiler cannot
  supply a correctly initialized cache of the required length.
- Two-pointer, sliding-window and monotonic-stack rules match narrow method
  shapes shown in [HybridExamples.java](../examples/HybridExamples.java).
  Rewrites, aliases, side effects and overflow can invalidate assumptions.
  Estimates are structural upper bounds, not proofs of termination.
- LIST_SCAN, REPEAT_SORT, STRING_COPY and OVERLAP include trade-offs. They
  are review prompts. Growing string copies can leave the bound unknown.
- The static models assume constant element work. List membership and
  linked access are bounded linearly. ArrayList indexed access is constant.
  Supported one-argument sorts use n log n. Hash lookups use a conservative
  linear bound. Constant string access and collection size have simple models.
- The ASM agent records selected java.util get, contains and containsKey
  receivers and the input of one-argument Arrays.sort and Collections.sort.
  CSV entries show maximum sizes by runtime type and operation. Trial work
  estimates charge list scans by size, sorting by n log2 n, and ordinary
  hash/random access by one. The agent calls size() on observed collections.
  Use ordinary JDK implementations with side-effect-free size methods.
- A size is flagged when mean modeled work exceeds median backward jumps
  plus median invocations. A flag at any size suppresses branch evidence
  for that sweep. This compares proxies and can overstate early hits.
  Counts exclude JDK internals.

## Auxiliary space

The static estimate excludes input storage and counts local scratch arrays,
helper stack usage, and recursion depth. Half-size recursion uses logarithmic
stack depth even when there are two recursive calls per level. A recognized
monotonic stack can retain up to n entries. Sorting uses a conservative
linear scratch bound. A local rectangular allocation includes all dimensions.
Repeated allocations, returned arrays and unsupported calls can produce
UNKNOWN. The estimate assumes no hidden retention through aliases, fields or
callbacks. It does not model JVM object headers, escape optimization, or GC.
CSV allocation counts and sampled heap are separate runtime observations.

```powershell
java -jar $cli analyze examples/HybridExamples.java --method=prefixSum
java -jar $cli analyze examples/HybridExamples.java --method=split
java -jar $cli analyze examples/HybridExamples.java --method=fibonacci
```

## Reproducing the evaluation

From the repository root, use PowerShell with Python 3 and JDK 25.

```powershell
.\benchmark\run.ps1
.\benchmark\run.ps1 -Mode full
```

Quick mode writes target/evaluation. It uses one JVM, five warmups and seven
measured invocations per size, fresh arguments, seed 2171, sorted binary
search inputs and random arrays elsewhere. The cubic ladder ends at 192.
The other ladders double from 64 to 2048. Quick mode uses timing only for
the empirical signal. Full mode writes target/evaluation-full and launches
four workers per size for 92 methods. It uses three warmups and seven trials.
The primary run starts 2,208 workers. The distribution check adds 528 more
by running one variant from 22 families on sorted data and pairing the results
with the original random sweep. Scalar recursion and binary search are excluded
because ordering is inapplicable or sorted input is required. Both modes use
the same symbolic rules and scorer.

The reference-quick directory preserves the earlier run before while and
enhanced-for support. Exact-match denominators
include abstentions. See predictions.csv for confidence, expected abstentions
and latency, timings.csv for medians and MAD, metrics.csv for precision and
recall, confidence.csv for evidence groups in new runs, and confusion.csv
for label pairs. The primary sweep uses one distribution per method. See
distribution-check.csv for the paired evidence categories, including strong
evidence when observed. Each pair reuses the same method, so those rows are
not independent examples. Static latency includes parsing
the entire source file. The small synthetic suite contains near-duplicates.
Do not use it to claim calibrated confidence or general accuracy.

Run `python benchmark/check_reference.py benchmark/reference-full` to check
the saved labels, inputs and aggregate predictions. Maven clean removes
generated reports and benchmark output under target. Preserve a run by copying
the files you need to another directory before rebuilding with clean.

LibraryScaling records median batch times after five warmups across eleven
samples. In the earlier quick run 512 missing ArrayList lookups took 724 µs at
2,048 elements and 2,817 µs at 8,192. For 4,096 HashSet lookups the
corresponding times were 21 and 21 µs. These ordinary hashes give evidence
about typical behavior only. Sorting includes random inputs. JIT compilation
and short batches can distort slopes even when the model is reasonable.
