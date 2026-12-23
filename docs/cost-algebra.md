Variables:
  n and m are independent input dimensions.
  For asymptotic dominance, input dimensions are positive integers (at least 1).
  The input specification may provide stronger constraints; this initial algebra
  does not use upper bounds or relationships between dimensions.

Terms:
  n^2 means n multiplied by n.
  n log(n) means n multiplied by log(n).
  n*m means independent dimensions multiplied.
  1 means constant work.

Addition:
  n + n normalizes to n.
  n^2 + n normalizes to n^2.
  n*m + n normalizes to n*m under the positive-dimension convention (m >= 1).

Multiplication:
  n * n becomes n^2.
  n * m becomes n*m.
  UNKNOWN multiplied by any cost is UNKNOWN.

Worst-case branch:
  Union the terms from both arms and normalize by dominance. A term dominated
  by another is removed; incomparable terms are both retained. For example,
  max(n, n^2) normalizes to n^2, while max(n, m) retains m + n as a safe
  sum-style upper bound. The sum notation here represents an upper-bound set
  of growth terms; it does not claim that both branches execute.

Formatting:
  Products are printed as factors joined by ` * `, powers use `^`, and
  logarithmic factors use `log(variable)`. Terms are sorted deterministically.

Exponent arithmetic:
  Powers are non-negative integers. If multiplying terms would overflow the
  integer exponent representation, the operation throws ArithmeticException
  rather than silently returning a smaller exponent.

Unknown:
  UNKNOWN added to or multiplied by any cost is UNKNOWN.
