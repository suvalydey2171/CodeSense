package io.github.suvalydey2171.codesense.core.ir;

/** A language-neutral statement used by the static analyzer. */
public sealed interface Statement permits Block, Loop, Conditional, Call, Operation {
}
