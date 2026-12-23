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

Supported loop bounds include simple `for` loops with a non-negative literal
start and a parameter-sized upper bound, `i++`, `i--`, positive constant steps,
and positive constant multiplication such as `i *= 2`. Nested loops whose
inner bound refers to the outer induction variable are conservatively modeled
by multiplying their bounds. This gives a safe asymptotic bound for triangular
loops, such as O(n²).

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
