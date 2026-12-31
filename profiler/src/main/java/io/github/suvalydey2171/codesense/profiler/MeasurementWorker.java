package io.github.suvalydey2171.codesense.profiler;

import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicLong;
import io.github.suvalydey2171.codesense.profiler.instrumentation.EventCounter;

/** Child-JVM entry point. Keep its stdout protocol small and stable for the parent. */
public final class MeasurementWorker {
    private static volatile Object resultSink;

    private MeasurementWorker() { }

    public static void main(String[] args) {
        if (args.length != 9) throw new IllegalArgumentException("Invalid worker arguments");
        try {
            String className = args[0];
            String methodName = args[1];
            int size = Integer.parseInt(args[2]);
            int scaledParameter = Integer.parseInt(args[3]);
            int warmups = Integer.parseInt(args[4]);
            int repetitions = Integer.parseInt(args[5]);
            MeasurementMode mode = MeasurementMode.valueOf(args[6]);
            long seed = Long.parseLong(args[7]);
            WorkerSamples samples = measure(className, methodName, size, scaledParameter,
                    warmups, repetitions, mode, seed, ProfileRequest.Distribution.valueOf(args[8]));
            System.out.println(mode + "\t" + encode(samples.values()) + "\t" + encode(samples.auxiliaryValues())
                    + "\t" + EventCounter.summary(repetitions));
        } catch (Throwable error) {
            error.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private static WorkerSamples measure(String className, String methodName, int size,
                                      int scaledParameter, int warmups, int repetitions,
                                      MeasurementMode mode, long seed, ProfileRequest.Distribution distribution) throws Exception {
        PrintStream originalOut = System.out;
        try (PrintStream discard = new PrintStream(OutputStream.nullOutputStream())) {
            System.setOut(discard);
            return run(className, methodName, size, scaledParameter, warmups, repetitions, mode, seed, distribution);
        } finally {
            System.setOut(originalOut);
        }
    }

    private static WorkerSamples run(String className, String methodName, int size, int scaledParameter,
                                     int warmups, int repetitions, MeasurementMode mode, long seed,
                                     ProfileRequest.Distribution distribution) throws Exception {
        Class<?> targetClass = Class.forName(className);
        List<Method> methods = java.util.Arrays.stream(targetClass.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()) && method.getName().equals(methodName)).toList();
        if (methods.size() != 1) throw new IllegalArgumentException(
                methods.isEmpty() ? "No public method named " + methodName
                        : "Method is overloaded; profiling requires an unambiguous method name");
        Method method = methods.getFirst();
        if (scaledParameter >= method.getParameterCount()) throw new IllegalArgumentException("Scaled parameter index is outside the method signature");
        Object target = Modifier.isStatic(method.getModifiers()) ? null
                : targetClass.getDeclaredConstructor().newInstance();
        long seedCursor = seed;
        for (int i = 0; i < warmups; i++) {
            Object[] input = generateArguments(method, size, scaledParameter, seedCursor++, distribution);
            resultSink = invoke(method, target, input);
        }
        EventCounter.beginTrials();
        List<Long> samples = new ArrayList<>(repetitions);
        List<Long> auxiliarySamples = new ArrayList<>(repetitions);
        if (mode == MeasurementMode.TIMING) {
            for (int i = 0; i < repetitions; i++) {
                Object[] input = generateArguments(method, size, scaledParameter, seedCursor++, distribution);
                long start = System.nanoTime();
                resultSink = invoke(method, target, input);
                samples.add(System.nanoTime() - start);
            }
        } else if (mode == MeasurementMode.HEAP) {
            for (int i = 0; i < repetitions; i++) {
                Object[] input = generateArguments(method, size, scaledParameter, seedCursor++, distribution);
                resultSink = null;
                System.gc();
                long baseline = usedHeap();
                AtomicLong peak = new AtomicLong(baseline);
                Thread sampler = Thread.ofPlatform().daemon().start(() -> {
                    while (!Thread.currentThread().isInterrupted()) {
                        peak.accumulateAndGet(usedHeap(), Math::max);
                        java.util.concurrent.locks.LockSupport.parkNanos(1_000_000);
                    }
                });
                try {
                    resultSink = invoke(method, target, input);
                    peak.accumulateAndGet(usedHeap(), Math::max);
                } finally {
                    sampler.interrupt();
                    sampler.join();
                }
                java.lang.ref.Reference.reachabilityFence(input);
                samples.add(peak.get());
                auxiliarySamples.add(baseline);
            }
        } else if (mode == MeasurementMode.MEMORY) {
            java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
            if (!(bean instanceof com.sun.management.ThreadMXBean allocationBean)
                    || !allocationBean.isThreadAllocatedMemorySupported()) {
                throw new UnsupportedOperationException("This JVM does not expose per-thread allocated-byte measurements");
            }
            allocationBean.setThreadAllocatedMemoryEnabled(true);
            long threadId = Thread.currentThread().threadId();
            for (int i = 0; i < repetitions; i++) {
                Object[] input = generateArguments(method, size, scaledParameter, seedCursor++, distribution);
                resultSink = null;
                System.gc();
                long heapBefore = usedHeap();
                long before = allocationBean.getThreadAllocatedBytes(threadId);
                resultSink = invoke(method, target, input);
                long after = allocationBean.getThreadAllocatedBytes(threadId);
                samples.add(Math.max(0, after - before));
                System.gc();
                auxiliarySamples.add(usedHeap() - heapBefore);
                java.lang.ref.Reference.reachabilityFence(input);
            }
        } else {
            for (int i = 0; i < repetitions; i++) {
                Object[] input = generateArguments(method, size, scaledParameter, seedCursor++, distribution);
                EventCounter.reset();
                resultSink = invoke(method, target, input);
                samples.add(EventCounter.backEdges());
                auxiliarySamples.add(EventCounter.methodCalls());
            }
        }
        return new WorkerSamples(samples, auxiliarySamples);
    }

    private static Object invoke(Method method, Object target, Object[] input) throws Exception {
        try {
            return method.invoke(target, input);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception exception) throw exception;
            if (cause instanceof Error fatal) throw fatal;
            throw error;
        }
    }

    private static long usedHeap() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static String encode(List<Long> values) {
        return values.isEmpty() ? "-" : String.join(",", values.stream().map(String::valueOf).toList());
    }

    private record WorkerSamples(List<Long> values, List<Long> auxiliaryValues) { }

    private static Object[] generateArguments(Method method, int size, int scaledParameter, long seed, ProfileRequest.Distribution distribution) {
        Class<?>[] types = method.getParameterTypes();
        Type[] genericTypes = method.getGenericParameterTypes();
        Object[] arguments = new Object[types.length];
        for (int index = 0; index < types.length; index++) {
            int length = index == scaledParameter ? size : 1;
            arguments[index] = generate(types[index], genericTypes[index], length,
                    new SplittableRandom(seed + index * 0x9E3779B97F4A7C15L));
            if (index == scaledParameter) arguments[index] = arrange(arguments[index], distribution);
        }
        return arguments;
    }

    private static Object arrange(Object input, ProfileRequest.Distribution distribution) {
        if (input instanceof Boolean || input instanceof Character) {
            throw new IllegalArgumentException("A boolean or character cannot represent input size");
        }
        if (distribution == ProfileRequest.Distribution.RANDOM) return input;
        if (input instanceof Number) throw new IllegalArgumentException("Ordering requires a sequence parameter");
        if (input instanceof String text) {
            char[] chars = text.toCharArray();
            arrange(chars, distribution);
            return new String(chars);
        }
        if (input instanceof List<?> list) {
            arrangeList(list, distribution);
            return list;
        }
        if (input instanceof int[] ints) java.util.Arrays.sort(ints);
        else if (input instanceof long[] longs) java.util.Arrays.sort(longs);
        else java.util.Arrays.sort((char[]) input);
        int length = java.lang.reflect.Array.getLength(input);
        boolean equal = distribution == ProfileRequest.Distribution.EQUAL;
        if (distribution != ProfileRequest.Distribution.SORTED) {
            for (int i = 0; i < (equal ? length : length / 2); i++) {
                int j = equal ? 0 : length - i - 1;
                Object value = java.lang.reflect.Array.get(input, j);
                if (!equal) java.lang.reflect.Array.set(input, j, java.lang.reflect.Array.get(input, i));
                java.lang.reflect.Array.set(input, i, value);
            }
        }
        return input;
    }

    private static <T> void arrangeList(List<T> list, ProfileRequest.Distribution distribution) {
        list.sort(null);
        if (distribution == ProfileRequest.Distribution.REVERSE) java.util.Collections.reverse(list);
        if (distribution == ProfileRequest.Distribution.EQUAL) java.util.Collections.fill(list, list.getFirst());
    }

    private static Object generate(Class<?> type, Type genericType, int size, SplittableRandom random) {
        if (type == int[].class) {
            int[] values = new int[size];
            for (int i = 0; i < size; i++) values[i] = random.nextInt();
            return values;
        }
        if (type == long[].class) {
            long[] values = new long[size];
            for (int i = 0; i < size; i++) values[i] = random.nextLong();
            return values;
        }
        if (type == String.class) {
            StringBuilder value = new StringBuilder(size);
            for (int i = 0; i < size; i++) value.append((char) ('a' + random.nextInt(26)));
            return value.toString();
        }
        if (type == List.class || type == ArrayList.class || type == Collection.class) {
            Class<?> elementType = listElementType(genericType);
            if (elementType != Integer.class && elementType != String.class && elementType != Long.class)
                throw new IllegalArgumentException("Unsupported list element: " + elementType);
            List<Object> values = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                if (elementType == String.class) values.add("v" + random.nextInt());
                else if (elementType == Long.class) values.add(random.nextLong());
                else values.add(random.nextInt());
            }
            return values;
        }
        if (type == int.class || type == Integer.class) return size;
        if (type == long.class || type == Long.class) return (long) size;
        if (type == double.class || type == Double.class) return (double) size;
        if (type == float.class || type == Float.class) return (float) size;
        if (type == short.class || type == Short.class) return checkedShort(size);
        if (type == byte.class || type == Byte.class) return checkedByte(size);
        if (type == boolean.class || type == Boolean.class) return false;
        if (type == char.class || type == Character.class) return 'a';
        throw new IllegalArgumentException("Unsupported parameter type: " + type.getTypeName());
    }

    private static short checkedShort(int size) {
        if (size > Short.MAX_VALUE) throw new IllegalArgumentException("Size exceeds short range");
        return (short) size;
    }

    private static byte checkedByte(int size) {
        if (size > Byte.MAX_VALUE) throw new IllegalArgumentException("Size exceeds byte range");
        return (byte) size;
    }

    private static Class<?> listElementType(Type type) {
        if (type instanceof ParameterizedType parameterized
                && parameterized.getActualTypeArguments().length == 1
                && parameterized.getActualTypeArguments()[0] instanceof Class<?> elementType) return elementType;
        return Integer.class;
    }
}
