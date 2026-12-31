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

Two independent nested doubling loops starting at 1 give `O((log(n))^2)`.
A linear scan enclosing a doubling loop gives `O(n * log(n))`.
If the outer counter doubles and the inner scan runs up to that counter,
the analyzer gives a conservative O(n log n) bound. A tighter O(n) bound
requires summing the geometric series.

The analyzer assumes nonnegative size parameters and arithmetic without
overflow. Direct changes to the counter or bound variable inside the body
prevent inference. Changes through aliases can still escape detection.

For increasing loops, the start must be a non-negative integer literal. A start
from another parameter is not currently proven. The CLI accepts enhanced
`for` over an array parameter and a block-bodied `while (i < limit)` immediately
after a zero initialization, ending in an unconditional positive constant
increment. Other while shapes, `do-while`, division/subtraction in bounds, variable steps, and unresolved method
calls do not get guessed bounds. They return PARTIAL or UNKNOWN with an
explanation. The analysis estimates asymptotic time; constant-factor changes
such as `i++` to `i+=2` intentionally keep the same O(n) output. Use the
empirical profiler’s backward-branch counts to observe the smaller iteration
count.

Branches use worst-case composition. Early exits are retained in the IR but do
not reduce the worst-case estimate. Unknown loop bounds and unresolved calls
produce `UNKNOWN` costs and a PARTIAL or UNKNOWN status instead of a guessed
number. The original no-argument analyzer keeps its M1 rules. Call summaries, recursion,
library cost models and selected amortized patterns are available in the
[extended CLI analyzer](hybrid.md). Its auxiliary-space rules cover selected
arrays, call stacks and scratch storage. Relationships between dimensions remain open.

The planned IR design checkpoint also has a minimal Python adapter spike. Run
its tests with `python -m unittest scripts.test_python_ir_spike`; it emits the
same node names and fields as the core IR, but deliberately does not estimate
Python costs.
