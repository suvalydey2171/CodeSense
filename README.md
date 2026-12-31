# CodeSense

[![Build](https://github.com/suvalydey2171/CodeSense/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/suvalydey2171/CodeSense/actions/workflows/build.yml)
![JDK 25](https://img.shields.io/badge/JDK-25-176952)
![Maven Wrapper](https://img.shields.io/badge/Maven-Wrapper-B32D54)

CodeSense estimates the worst-case time and auxiliary space of a Java method.
It can also run that method on increasing input sizes and compare its source
bound with timing, loop activity and allocation measurements.

[Testing walkthrough](docs/checking-codesense.md) · [Supported Java patterns](docs/m1-static-analyzer.md) · [Profiler](docs/m2-profiler.md) · [Hybrid reports](docs/hybrid.md) · [Benchmark results](#results)

## Quick start

Use JDK 25 and open PowerShell in the repository root. The Maven Wrapper
builds the CLI and runs the Java tests. The first command after the build
analyzes [a linear scan with a doubling inner loop](examples/ComplexityExamples.java)
without running it.

```powershell
.\mvnw.cmd -B verify
$cli = 'cli/target/codesense-cli-0.1.0-SNAPSHOT.jar'
java -jar $cli analyze examples/ComplexityExamples.java --method=mixed
```

```text
Method: long mixed(int[])
Time:   O(a * log(a))
Auxiliary space: O(1)
Status: ANALYZED
```

Here `a` means the array length. To measure the same method, run the following
commands. Both `hybrid` and `profile` execute code with your permissions.
Use trusted inputs only.

```powershell
java -jar $cli hybrid examples/ComplexityExamples.java --method=mixed --sizes=4096,8192,16384,32768,65536,131072 --warmups=10 --repetitions=15 --output=target/demo
Invoke-Item target/demo/index.html
```

On macOS or Linux, use `./mvnw -B verify`, set `cli=cli/target/codesense-cli-0.1.0-SNAPSHOT.jar`,
and open `target/demo/index.html` in your browser.

## Reading the report

In this run the source and backward jumps agreed on O(n log n), while the
timing fit selected O(n²). CodeSense kept the source bound and flagged the
disagreement. Each dot is a median across 15 calls. Your timings may vary.

<img src="docs/report-preview.png" width="720" alt="CodeSense report for mixed showing low confidence, runtime and backward-jump graphs, and the measurement table">

Try these other methods in [ProfileTarget.java](examples/ProfileTarget.java).
The sections below describe the full design, including planned features.

| Example | Static time | What to look for when profiling |
|---|---|---|
| `sum` | O(n) | Doubling the length doubles the loop count. |
| `inversions` | O(n²) | Each element is compared with all earlier elements. |
| `isSorted` | O(n) | Sorted input requires a full scan. A descending pair can end it immediately. |

## 1. Problem Statement

Understanding the time and space complexity of a program is essential in software development and competitive programming. Estimating it automatically is difficult because:

- Loops may have fixed, input-dependent, or logarithmic iteration counts.
- Nested loops do not necessarily imply quadratic complexity (two-pointer and monotonic-stack algorithms are linear).
- Recursive functions may have complicated recurrence relations.
- Library operations have different costs depending on the underlying data structure.
- Early termination and input distribution change observed execution time.
- Runtime measurements are affected by hardware, JIT compilation, garbage collection and other environmental factors.

Determining the exact complexity of an arbitrary program is undecidable in general. CodeSense combines structural analysis with measured behaviour and explicitly reports uncertainty where necessary.

---

## 2. Project Objectives

1. Parse source code and identify important structural elements.
2. Estimate worst-case time and auxiliary space complexity using static analysis.
3. Profile programs using inputs of increasing sizes.
4. Fit observed performance data to candidate complexity models.
5. Compare static estimates against empirical observations.
6. Identify inefficient coding patterns and suggest optimizations.
7. Compare alternative implementations of the same algorithm.
8. Provide a constraint-aware performance estimate for competitive programming problems.
9. Evaluate the analyzer against a labelled benchmark suite.

**Release plan:** milestones M1 to M4 form the **core release** (a complete, measured, benchmarked Java analyzer). M5 to M7 are **stretch goals**.

---

## 3. Core Features

### 3.1 Static Complexity Analysis

The static analyzer examines a function without executing it. It identifies:

- Loops and nested loops
- Conditional branches and early exits
- Recursive calls
- Function and library calls
- Data structure operations
- Object and array allocations
- Input-dependent iteration counts

**Semantics.** Unless stated otherwise, the static analyzer estimates **worst-case** time under the declared input specification (Section 4.4). Conditional branches contribute their most expensive arm. Early exits (`break`, `return`) do not reduce the worst-case bound, but are recorded in the IR as an *early-exit flag* so the reconciler can explain best-case vs worst-case differences.

It produces symbolic estimates such as O(1), O(log n), O(n), O(n log n), O(n²), O(2ⁿ), and multi-variable forms such as O(n × m).

Each result carries an analysis status:

- **ANALYZED:** the relevant structure was successfully understood.
- **PARTIAL:** some constructs could not be fully resolved.
- **UNKNOWN:** the analyzer cannot make a reliable estimate.

#### Amortized pattern detection

Naive nested-loop multiplication would label two-pointer algorithms O(n²). A dedicated pass recognizes patterns where a pointer has a **bounded total number of advances**: it advances by at least one position per step, is never reset within the enclosing loop, and ranges over a structure of size n, so it advances at most O(n) times in total. Merely moving in one direction is not sufficient; the total number of advances must be bounded.

The amortized bound is then the total number of pointer advances multiplied by the (known) cost of the loop body.

Separate recognizers cover:

- **Two-pointer** algorithms
- **Sliding-window** algorithms
- **Monotonic-stack** algorithms

They share the amortization principle but differ in structure. Partial matches return PARTIAL rather than a guess, and all three patterns are covered by the benchmark.

### 3.2 Empirical Performance Profiling

The profiler executes trusted programs on inputs of increasing size and collects three categories of measurements. To keep instrumentation overhead from contaminating timing, each input size is measured in a fresh JVM using **separate measurement runs**:

| Run | Instrumentation | Purpose |
|---|---|---|
| A | ASM agent | Taken backward jumps and ordinary method calls |
| B | Disabled | Execution time (repetitions, warm-up, median, noise estimate) |
| C | JVM allocation counters | Thread allocation and retained heap change |
| D | Heap sampler | Approximate peak heap and baseline |

#### A. Instrumented operation counts

A Java agent built on ASM instruments the analyzed class and counts:

- Backward branch executions (a proxy for loop iterations)
- Method invocations
- Selected operation events

Instrumented event counts are deterministic for equivalent deterministic executions under the same instrumentation configuration. They are **not** CPU instruction counts, and a backward branch is not automatically an exact loop iteration. Instrumentation modifies the bytecode and can affect execution behaviour, and concurrent or nondeterministic code can produce varying counts. Wall-clock timing is therefore collected separately, without the agent.

**Library work.** Only the analyzed class is instrumented, so work done inside JDK methods (`Collections.sort`, `ArrayList.contains`) would otherwise appear as a single invocation. At instrumented call sites of known library methods, the agent records the receiver's **runtime class** (resolving dynamic dispatch) and its observable **size**. CodeSense then reports two separate quantities and never merges them:

- **Observed events:** directly counted by instrumentation.
- **Estimated library work:** a library cost model applied to the observed receiver types and sizes. This is an estimate, not a measurement.

Runs where estimated library work dominates are flagged **LIBRARY-DOMINATED**. In that case the observed event count is treated as a lower bound, and execution time and allocation measurements become the primary empirical signal.

Instrumenting JDK classes themselves is out of scope.

#### B. Execution time

- Multiple repetitions and JVM warm-up
- Median execution time
- Each input size measured in a fresh JVM, so JIT state does not leak between sizes
- Measurement noise reported alongside results
- Collected without the instrumentation agent

#### C. Memory behaviour

Memory is reported as separate metrics, never collapsed into a single "space" number:

1. **Allocation volume:** per-thread allocated bytes (reliable, low noise).
2. **Approximate peak JVM heap usage:** sampled, so short-lived peaks can be missed; labelled approximate.
3. **Retained heap change:** signed difference after requesting garbage collection. Process memory reporting is planned.

Static auxiliary space complexity is a theoretical property, reported separately from all three. Heap usage includes implementation and runtime overhead and is not itself a space complexity.

### 3.3 Complexity Model Fitting

Candidate growth models:

| Candidate model | Expected growth |
|---|---|
| O(1) | Constant |
| O(log n) | Logarithmic |
| O(n) | Linear |
| O(n log n) | Linearithmic |
| O(n²) | Quadratic |
| O(n³) | Cubic |
| O(2ⁿ) | Exponential |

**Size ladders.** One geometric sequence does not fit every class:

- **Polynomial/logarithmic candidates:** geometric ladder, e.g. n = 2⁶ … 2²⁰, stopped early at the time limit.
- **Exponential candidates:** a separate ladder with small linear steps (e.g. n = 10 … 30) and a timeout. The model is tested by checking whether log(T) grows linearly in n.
- M2 accepts `--sizes=geometric`, `--sizes=small` or a comma-separated list. Automatic selection from the static result or a runtime budget is planned.

**Fitting procedure**

- Fit each candidate by least squares on the larger-input region, not the full range.
- Compare models using an information criterion (AIC/BIC) or cross-validated error, not R² alone.
- Use the log-log slope, with a confidence interval, as an independent estimate of polynomial degree.
- If the top two models are statistically hard to distinguish, report **INCONCLUSIVE** rather than forcing a classification.

**Known limitation:** O(1) versus O(log n) is very hard to separate empirically, so these two will frequently return INCONCLUSIVE. This is documented behaviour, not a defect.

**Multi-variable scope.** The first release profiles **one input dimension at a time**: fix m and sweep n, then fix n and sweep m. This yields per-variable growth exponents and avoids confusing the effects of two changing variables. Marginal sweeps cannot fully distinguish interaction forms such as n·m from n + m (with a large fixed m, n + m looks flat in n), so a small set of cross-points (both variables large) is added as a consistency check. A full two-dimensional profiling grid is planned for M7.

### 3.4 Hybrid Analysis and Reconciliation

The static analyzer and empirical profiler work independently; their results are then compared.

| Static estimate | Empirical observation | Interpretation |
|---|---|---|
| O(n) | O(n) | Strong agreement |
| O(n²) | O(n) | Investigate input dependence, early termination, or amortized behaviour |
| O(n log n) | O(n²) | Investigate implementation details, library-dominated runs, or measurement conditions |
| Unknown | O(n log n) | Empirical evidence available; static analysis incomplete |

Because the static result is worst-case, the reconciler compares it against empirical results **per input distribution** (random, sorted, reverse-sorted, adversarial), not a single aggregate. A static O(n) versus empirical O(1) on random input may simply be a best case with early exit.

Agreement is useful evidence, not proof.

The report includes: static estimate, empirical estimate, measurement conditions, input distributions tested, agreement or disagreement, possible explanations, confidence level, and known limitations.

Confidence labels: **STRONG EVIDENCE**, **MODERATE EVIDENCE**, **LOW CONFIDENCE**, **INCONCLUSIVE**. Confidence depends on static-analysis reliability, model-fit separation, input-size coverage, input-distribution coverage, whether the run was library-dominated, and agreement between the two approaches.

### 3.5 Optimization Suggestions

A rule-based engine identifies potentially inefficient patterns.

| Pattern | Possible improvement | Language |
|---|---|---|
| Repeated linear membership checks | Use a suitable hash-based set | All |
| Sorting repeatedly inside a loop | Move sorting outside the loop where valid | All |
| String concatenation inside a loop | Consider a mutable string builder | All |
| Repeated loop-invariant calculations | Compute once outside the loop | All |
| Repeated recursive subproblems | Consider memoization or dynamic programming | All |
| Large objects passed by value | Consider passing by reference | **C++ only** |

Each suggestion includes a pattern identifier, severity, explanation, suggested improvement, and assumptions and trade-offs. Rules must avoid simplistic matching: nested loops are not necessarily O(n²).

The initial release implements a small, well-tested subset of these rules rather than all of them.

### 3.6 Implementation Comparison

*(Stretch goal, M7.)* CodeSense will let users compare two implementations of the same algorithm on:

- Correctness on common generated test cases
- Execution time and instrumented operation counts
- Memory behaviour
- Scaling with input size
- Crossover points where one implementation becomes faster

Example: nested linear search O(n × m) versus hash-set-based search, expected O(n + m), including the memory trade-off. Differential testing and automatic failing-input reduction (delta debugging) are planned future extensions.

### 3.7 Competitive Programming TLE Predictor

*(Stretch goal, M7.)* Estimates whether an implementation is likely to fit given constraints.

Inputs: input constraints, time limit, memory limit, language, complexity estimate, calibration data.

The predictor runs a short **calibration micro-benchmark on the host machine** and states the calibration in its output, rather than assuming a universal operations-per-second constant. Outputs: likely safe, borderline, likely to exceed the limit. This is an estimate, not a guarantee of acceptance by an online judge.

---

## 4. System Architecture

```text
                  SOURCE CODE
                       |
                       v
                LANGUAGE PARSER
                       |
                       v
              INTERMEDIATE REPRESENTATION
                       |
              +--------+--------+
              |                 |
              v                 v
       STATIC ANALYZER      PROFILER HARNESS
              |                 |
              v                 v
       SYMBOLIC COST       MEASURED RESULTS
          ESTIMATES         AND MODEL FIT
              |                 |
              +--------+--------+
                       |
                       v
                RECONCILIATION
                       |
              +--------+--------+
              |        |        |
              v        v        v
           REPORT   OPTIMIZER  TLE PREDICTOR
```

### 4.1 Language Parsers

| Language | Parser approach | Priority |
|---|---|---|
| Java | JavaParser + Symbol Solver | First |
| Python | Built-in `ast` module | Second |
| C++ | Tree-sitter or libclang | Third |

JavaParser is chosen because type and symbol resolution matter for library-operation costs: `contains()` differs for `ArrayList`, `LinkedList`, `HashSet` and `TreeSet`. Symbol resolution depends on available declarations and classpath information; unresolved types are represented explicitly, never guessed.

**Design checkpoint:** a small throwaway Python adapter spike is built early (after M1) to test the IR against a second language before the IR hardens around Java.

### 4.2 Intermediate Representation (IR)

A shared, language-independent representation. Components:

- `ProgramIR`, `FunctionNode`, `ParameterNode`
- `LoopNode` (variable, initialization, condition, update, bound expression, monotonicity info)
- `ConditionalNode`, `CallNode`, `AllocationNode`
- `ExpressionNode`, `TypeInformation`
- Early-exit flags on control-flow nodes

Language-specific library semantics stay in separate cost models.

### 4.3 Symbolic Cost Algebra

Costs are a dedicated symbolic type, not strings. A cost is a **normalized sum of monomials**, where each monomial is a product of variables raised to powers, optionally with logarithmic factors (e.g. `n²`, `n·m`, `n·log n`), plus special terms for exponentials and UNKNOWN.

| Program structure | Cost composition |
|---|---|
| Sequential statements | Add costs |
| Nested loops | Multiply iteration count and body cost |
| Conditional branches | Take the worst-case arm |
| Function calls | Substitute the callee's cost summary, mapping argument sizes |
| Dependent loops | Symbolic summation, then simplification |

**Simplification with several variables.** There is no total order between `n` and `m`, so "take the max" is not generally valid. A term is dropped only if another term dominates it in *every* variable. For example, `n² + n → n²`. M0 assumes independent positive dimensions, so `n·m + n → n·m`. For each dimension a higher polynomial power dominates any fixed logarithmic power. Terms such as `n + m` remain separate.

UNKNOWN absorbs: any sum or product containing an unresolved cost remains unresolved and drives the PARTIAL/UNKNOWN status.

M0 implements addition, multiplication, worst-case choice, substitution and simplification. General symbolic summation and static exponential terms remain planned.

### 4.4 Input Specification

Input-size interpretation is essential to both static analysis and profiling.

```java
void solve(int[] arr, int k) { ... }
```

```text
n = arr.length
k = scalar parameter, 1 <= k <= n
```

The specification distinguishes collection length, scalar numeric value, integer bit length, and multiple independent dimensions. This matters because an algorithm looping up to a numeric value `n` is O(n) in value but O(2ᵇ) in bit length `b = log₂ n`.

Defaults are inferred for common signatures (`int[]`, `String`, `List<T>`, `int n`); a config file or annotation overrides them. The specification also drives the profiler's input generators.

### 4.5 Call Graph and Interprocedural Analysis

CodeSense builds a call graph over the analyzed program to:

- Reuse complexity summaries of helper functions
- Substitute callee costs into callers
- Identify recursive calls and mutually recursive groups using Strongly Connected Components

Basic function summaries come first; advanced recurrence analysis comes later. External calls use known library cost models or are marked unresolved. Recurrences are solved with the Master theorem first, recursion trees second, and memoization or DP detection (cost = number of states × transition cost) as a separate pass.

### 4.6 Profiler Harness

The harness is the component that actually runs analyzed code. It:

- Loads the target class and invokes the method via reflection or a generated runner
- Builds inputs from the input specification, using per-type generators (`int[]`, `String`, `List<Integer>`, `int`) and **fixed seeds**
- Generates fresh inputs for every trial so mutating methods receive unprocessed data
- Supports random, sorted, reverse-sorted and equal-value sequences
- Starts four JVMs per size, one per measurement mode, each with its own timeout
- Attaches the ASM agent only for Run A
- Records the environment (JDK version, JVM flags, hardware) with every result

---

## 5. Technology Stack

### Core release

| Component | Technology |
|---|---|
| Core language | Java |
| Build system | Maven |
| Java parsing | JavaParser + Symbol Solver |
| Symbolic analysis | Custom Cost Algebra |
| Numerical fitting | Apache Commons Math or custom implementations |
| Instrumentation | ASM (Java agent) |
| Testing | JUnit |
| Version control | Git and GitHub |

### Stretch extensions

| Component | Technology |
|---|---|
| Python parser | Python `ast` |
| C++ parser | Tree-sitter / libclang |
| Backend | Spring Boot |
| Frontend | React |
| Database | SQLite initially, PostgreSQL later |
| Execution isolation | Hardened disposable containers/workers |
| Asynchronous tasks | Worker pool, Redis if needed |

The first version remains a manageable Java application with a modular layout (separate `core`, `parser-java`, `profiler` and `cli` modules are recommended to enforce the IR boundary). Infrastructure is added only when required.

---

## 6. Development Roadmap

Priority: a working end-to-end system over implementing every feature at once.

### Core release (M0 to M4)

**M0: Architecture and Foundation**
- Set up the Maven project (multi-module recommended)
- Define the initial IR, Input Specification, and Cost Algebra (monomial representation)
- Establish unit-testing conventions

*Milestone:* clear architecture and a working skeleton.

**M1: Java Static Analyzer**
- Integrate JavaParser
- Parse functions; extract loops and conditionals; convert to IR
- Loop bound extraction (`i++`, `i *= 2`, dependent bounds)
- Basic symbolic cost calculation
- Command-line interface
- *Checkpoint:* Python adapter spike to validate the IR

*Milestone:* analyze a simple Java function and produce a static estimate.

**Current M1 implementation note:** the first Java analyzer supports symbolic
worst-case time estimates for simple `for` loops, arithmetic bounds over known
dimensions, conditionals, independent and nested dependent loop bounds, and
array-length dimensions. It reports unresolved
loops and calls explicitly. See [the M1 guide](docs/m1-static-analyzer.md) for
build/run instructions and the supported subset. A standard-library-only
[Python AST adapter spike](scripts/python_ir_spike.py) checks that Python blocks,
loops, conditionals and calls can use the same IR shape.

The [M2 guide](docs/m2-profiler.md) covers the implemented generators, independent fits, raw CSV format and limitations.

**M2: Empirical Profiler**
- Profiler harness (reflection runner, input generators, fresh-JVM execution)
- Separate measurement runs: timing, allocation and memory, instrumented counts
- ASM-based instrumentation and event counts
- Curve fitting with size ladders and model selection (one input dimension at a time)

*Milestone:* an empirical complexity estimate from actual measurements.

**M3: Hybrid Analysis**
- Function summaries and call graph
- Library cost models, library receiver recording, and library-dominated detection
- Recursive patterns (Master theorem) and memoization detection
- Amortized pass (two-pointer, sliding window, monotonic stack)
- Reconciliation with per-distribution comparison and confidence reporting

*Milestone:* a complete hybrid analysis report.

**M4: Evaluation and First Release**
- Initial smell-detection rules (small, tested subset)
- Optimization explanations
- Labelled benchmark suite and evaluation
- Library cost model validation (microbenchmarks)
- Minimal HTML/Markdown report with a runtime-vs-n plot generated from the CLI
- Documentation, limitations, reproducibility

*Milestone:* a measurable, defensible first release.

### Stretch goals (M5 to M7)

**M5: Python Support.** Python AST adapter, Python-specific cost models, cross-language tests.

**M6: C++ Support.** C++ parser and cost models, native profiling, common competitive-programming patterns.

**M7: Advanced Platform.** Web interface, hardened execution environment, implementation comparison, TLE predictor, differential testing with test-case shrinking, multi-variable profiling grid.

---

## 7. Benchmarking and Evaluation

CodeSense has a local suite of [92 labelled Java methods](benchmark/labels.csv) covering:

- Constant, logarithmic, linear and linearithmic algorithms
- Quadratic and cubic algorithms
- Sorting and searching
- Recursion and dynamic programming
- Nested loops, two-pointer, sliding-window and monotonic-stack (amortized) algorithms
- Input-dependent behaviour; best-case and worst-case differences
- Library-heavy implementations

It also includes cases where the correct output is `UNKNOWN`, `PARTIAL` or `INCONCLUSIVE`, and measures whether the tool abstains correctly.

**Avoiding leakage.** The first 80 methods are closely related synthetic variants across 20 families. A separate 12 methods cover six additional families. Every family stays within one split.

### Methodology

Each benchmark entry carries a `family_id` (the algorithmic template) and a `variant_id` (renamings, loop rewrites, helper extraction, equivalent implementations). The dataset is split **by family, not by individual program**: all variants of a template go into the same split. This prevents renamed copies of a development example from inflating held-out results.

The development and validation sets informed implementation changes. The local holdout was written after freezing the rules. All three sets were authored in this project. The holdout has now been inspected, so future tuning needs a new independent evaluation.

### Metrics

- Static, empirical and hybrid accuracy
- Precision and recall; confusion matrix
- Inconclusive rate and abstention correctness
- **Calibration:** do high-confidence results turn out correct more often than low-confidence ones?
- Analysis latency and profiling overhead

No accuracy figure is claimed until it has been measured on the actual benchmark.

### Results

| Metric | Static only | Empirical only | Hybrid |
|---|---|---|---|
| Exact matches, all splits | 84/92 | 7/92 | 85/92 |
| No estimate, all splits | 8/92 | 77/92 | 7/92 |
| Exact matches, previously inspected holdout | 8/12 | 2/12 | 9/12 |

These local regression results come from the December 31, 2026 run on
Windows 11 with JDK 25.0.5.0.3. Static analysis took a median 7.15 ms per
method. Profiling took 3.19 s including JVM starts. Each size and mode
ran in a separate JVM. Other work on the machine can affect timings.

The empirical column scores timing alone. For `selection`, static analysis
abstained and the timing fit supplied the correct O(n²) estimate with low
confidence. This single case accounts for the difference in exact matches.
Timing abstained on 77 methods. Branch counts inform confidence, and an
inconclusive confidence label can accompany a static estimate. These synthetic
families have informed development, so this run cannot establish accuracy
on unseen code.

Run `.\benchmark\run.ps1 -Mode full` with Python 3 and JDK 25 or inspect the
[reference predictions](benchmark/reference-full/predictions.csv),
[confusion matrices](benchmark/reference-full/confusion.csv),
[paired distributions](benchmark/reference-full/distribution-check.csv) and
[library measurements](benchmark/reference-full/library.csv).
The historical [quick run](benchmark/reference-quick/predictions.csv) predates
the array and while-loop changes and used shared-JVM timing.

---

## 8. Testing Strategy

- **Golden-file tests:** source in, expected IR and cost out, for each analyzer pass
- **Cost algebra property tests:** simplification is idempotent, dominance is correct across variables, UNKNOWN absorbs
- **Curve fitter tests on synthetic data:** known models with injected noise; verify correct selection and correct INCONCLUSIVE behaviour when models are indistinguishable
- **Harness tests:** seeded generators reproduce identical inputs; mutating functions are measured on fresh copies
- **Cost model validation:** microbenchmark each modelled library method (e.g. `ArrayList.contains`, `HashMap.get`, `Collections.sort`) and check the cost model against measured scaling
- **End-to-end tests:** the MVP functions (linear, quadratic) analyzed from source to report
- **CI:** automated build and test on every push (GitHub Actions)

---

## 9. Reproducibility

Every report records: JDK version and JVM flags, OS and hardware summary, random seeds, input sizes and distributions, number of repetitions, and tool version. Benchmark results are regenerated by a single documented command.

---

## 10. Execution Safety

The initial profiler runs only trusted benchmark code. Executing arbitrary submissions introduces security risk, so a future public-facing system requires:

- Disposable execution environments
- CPU and memory limits and wall-clock timeouts
- No network access; non-root execution
- Restricted system calls; read-only filesystem where possible
- Separate compilation and execution stages

Docker alone is not treated as a complete security boundary; public code execution requires additional hardening and review.

---

## 11. Initial MVP: The First End-to-End Goal

The first goal is a small but complete vertical slice:

1. Accept one Java function.
2. Parse it using JavaParser.
3. Extract a supported loop into IR.
4. Identify its input-size variable from the input specification.
5. Estimate its symbolic complexity using the Cost Algebra.
6. Execute trusted code on increasing input sizes through the harness.
7. Collect instrumented event counts.
8. Fit an empirical growth model.
9. Generate a CLI report comparing both estimates.

First success criterion: end-to-end analysis of simple linear and quadratic functions.

**Build order tip:** build the cost algebra and curve fitter first, testing the fitter against synthetic measurement data, so the bytecode instrumentation is the only unknown left when M2 begins.

---

## 12. Project Limitations

CodeSense is an estimation and analysis tool, not a formal proof system. The initial versions will not:

- Determine the exact complexity of every arbitrary program
- Guarantee online judge acceptance
- Fully understand every library or external dependency
- Reliably infer all input constraints without user guidance
- Treat runtime measurements as universal performance guarantees
- Reliably distinguish O(1) from O(log n) empirically
- Count work done inside JDK internals (it flags such runs as library-dominated instead)
- Fully determine interaction forms (n·m vs n + m) from per-variable sweeps alone
- Guarantee that instrumented event counts are unaffected by instrumentation overhead, concurrency, or nondeterministic code
- Execute untrusted code without a hardened isolation layer

When the analyzer cannot make a reliable prediction, it explains the limitation instead of inventing certainty.

---

## 13. Long-Term Vision

A language-independent analysis platform connecting compiler design, data structures and algorithms, static program analysis, runtime instrumentation, numerical modelling, performance engineering and software testing.

**The goal is not simply to label code as O(n) or O(n²). It is to understand, measure, compare, and explain how code scales.**

---

**Project status:** M0–M4 Java CLI preview and local benchmark available.
**Analyzer implementation language:** Java
**First analyzed language:** Java; Python and C++ next
**Category:** Developer Tools · Static Analysis · Algorithm Engineering · Performance Profiling
