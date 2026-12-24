package io.github.suvalydey2171.codesense.profiler.instrumentation;

import java.util.concurrent.atomic.AtomicLong;

/** Counters shared by the Java agent and its measurement worker. */
public final class EventCounter {
    private static final AtomicLong BACK_EDGES = new AtomicLong();
    private static final AtomicLong METHOD_CALLS = new AtomicLong();

    private EventCounter() { }

    public static void reset() {
        BACK_EDGES.set(0);
        METHOD_CALLS.set(0);
    }

    public static void loopBackEdge() { BACK_EDGES.incrementAndGet(); }
    public static void methodCall() { METHOD_CALLS.incrementAndGet(); }
    public static long backEdges() { return BACK_EDGES.get(); }
    public static long methodCalls() { return METHOD_CALLS.get(); }
}
