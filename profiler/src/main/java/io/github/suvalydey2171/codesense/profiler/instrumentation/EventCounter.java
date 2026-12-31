package io.github.suvalydey2171.codesense.profiler.instrumentation;

import java.util.concurrent.atomic.AtomicLong;

/** Counters shared by the Java agent and its measurement worker. */
public final class EventCounter {
    private static final AtomicLong BACK_EDGES = new AtomicLong();
    private static final AtomicLong METHOD_CALLS = new AtomicLong();

    private EventCounter() { }

    private static final java.util.Map<String, Integer> receivers = new java.util.TreeMap<>();
    private static double work;

    public static synchronized void beginTrials() {
        receivers.clear();
        work = 0;
    }

    public static synchronized void observe(Object receiver, String operation) {
        if (receiver == null) return;
        int size;
        if (receiver instanceof java.util.Collection<?> collection) size = collection.size();
        else if (receiver instanceof java.util.Map<?, ?> map) size = map.size();
        else if (receiver.getClass().isArray()) size = java.lang.reflect.Array.getLength(receiver);
        else return;
        receivers.merge(receiver.getClass().getTypeName() + "." + operation, size, Math::max);
        if (operation.equals("sort")) work += size * (Math.log(Math.max(2, size)) / Math.log(2));
        else if (receiver instanceof java.util.List<?> && (operation.equals("contains")
                || !(receiver instanceof java.util.RandomAccess))) work += size;
        else work++;
    }

    public static synchronized String summary(int repetitions) {
        return Math.round(work / repetitions) + ":" + receivers;
    }

    public static void reset() {
        BACK_EDGES.set(0);
        METHOD_CALLS.set(0);
    }

    public static void loopBackEdge() { BACK_EDGES.incrementAndGet(); }
    public static void methodCall() { METHOD_CALLS.incrementAndGet(); }
    public static long backEdges() { return BACK_EDGES.get(); }
    public static long methodCalls() { return METHOD_CALLS.get(); }
}
