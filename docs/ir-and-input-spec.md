# Core IR and Input Specification

The `core` module owns language-neutral structures. Parser adapters translate
language syntax into these types; analyzers attach facts as they discover them.

## Statements

- `Block` is an ordered sequence of statements.
- `Loop` has a body, an optional established iteration bound, and an early-exit
  flag. An absent bound means the analyzer has not established one. A present
  bound records whether it came from static analysis or a declaration.
- `Conditional` stores the source condition and its then branch, plus an
  optional else branch.
- `Call` stores a target name and argument expressions as source text. A later
  call-graph pass can resolve the target.
- `Operation` is a leaf for work or allocation that a cost pass can classify.

The IR does not assign cost just because a syntax node exists. For example, an
unknown loop bound remains unknown until an analysis pass proves a bound.

## Input dimensions

`InputSpecification` contains distinct `InputDimension` values. Each dimension
has a `Variable`, description, minimum and optional maximum. The current cost
algebra assumes independent dimensions for asymptotic dominance; minimum and
maximum are metadata and do not yet change normalization. Relationships such as
`m <= n` are intentionally not represented in this first version.

Example dimensions might be `n` for the number of records and `m` for the
number of queries. A declared finite maximum can support later practical limit
checks, while the asymptotic analyzer continues to reason about growth in the
dimension.
