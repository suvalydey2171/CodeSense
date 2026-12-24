# M1 Java Static Analyzer

Build and run the executable CLI from the repository root:

```powershell
.\mvnw.cmd -B -pl cli -am package
java -jar cli\target\codesense-cli-0.1.0-SNAPSHOT.jar analyze examples\LinearSearch.java --method=search
```

The analyzer parses the source with JavaParser, selects a method by name,
lowers blocks, loops, conditionals and calls into the core IR, then calculates a
symbolic worst-case time bound. The current default treats each method parameter
as an independent input dimension. An array parameter named `values` therefore
produces the dimension `values` for `values.length`.

## Implemented static-analysis cases

| Source pattern | Result | Notes |
|---|---|---|
| `for (i=0; i<n; i++)` | O(n) | `n` is a scalar parameter or a recognized size such as `values.length`. |
| `for (i=0; i<n; i+=2)` | O(n) | Constant step changes the iteration count, but not the Big-O class. |
| `for (i=n; i>0; i--)` | O(n) | Decreasing loops use the initialized size as their bound. |
| `for (i=1; i<n; i*=2)` | O(log n) | Multiplicative update must be a positive constant greater than one. |
| Bound `n*m` or `values.length * values.length` | O(n*m) or O(values²) | Bound expressions support `+` and `*` over known dimensions. |
| Nested `i<n`, `j<i` | O(n²) | The inner bound uses the proven outer induction bound. |
| `if` / `else` | Worst-case branch | Both paths are represented; the more costly path determines the estimate. |

For increasing loops, the start must be a non-negative integer literal. A start
from another parameter is not currently proven. `while`, `do-while`, enhanced
`for`, division/subtraction in bounds, variable steps, and unresolved method
calls do not get guessed bounds. They return PARTIAL or UNKNOWN with an
explanation. The analysis estimates asymptotic time; constant-factor changes
such as `i++` to `i+=2` intentionally keep the same O(n) output. Use the
empirical profiler’s backward-branch counts to observe the smaller iteration
count.

Branches use worst-case composition. Early exits are retained in the IR but do
not reduce the worst-case estimate. Unknown loop bounds and unresolved calls
produce `UNKNOWN` costs and a PARTIAL or UNKNOWN status instead of a guessed
number. At this milestone, `while` and `do-while` bounds are not inferred
because pre-loop induction state is not yet proven. Call summaries, recursion,
library cost models, auxiliary-space estimates and relationship constraints
between dimensions remain future work.

The planned IR design checkpoint also has a minimal Python adapter spike. Run
its tests with `python -m unittest scripts.test_python_ir_spike`; it emits the
same node names and fields as the core IR, but deliberately does not estimate
Python costs.
