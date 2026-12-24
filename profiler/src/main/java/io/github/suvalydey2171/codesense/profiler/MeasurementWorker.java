package io.github.suvalydey2171.codesense.profiler;

import java.io.ByteArrayOutputStream;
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
        if (args.length != 8) throw new IllegalArgumentException("Invalid worker arguments");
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
                    warmups, repetitions, mode, seed);
            System.out.println(mode + "\t" + encode(samples.values()) + "\t" + encode(samples.auxiliaryValues()));
        } catch (Throwable error) {
            error.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private static WorkerSamples measure(String className, String methodName, int size,
                                      int scaledParameter, int warmups, int repetitions,
                                      MeasurementMode mode, long seed) throws Exception {
        Class<?> targetClass = Class.forName(className);
        List<Method> methods = java.util.Arrays.stream(targetClass.getMethods())
                .filter(method -> method.getName().equals(methodName)).toList();
        if (methods.size() != 1) throw new IllegalArgumentException(
                methods.isEmpty() ? "No public method named " + methodName
                        : "Method is overloaded; profiling requires an unambiguous method name");
        Method method = methods.getFirst();
        if (scaledParameter >= method.getParameterCount()) throw new IllegalArgumentException("Scaled parameter index is outside the method signature");
        Object target = Modifier.isStatic(method.getModifiers()) ? null
                : targetClass.getDeclaredConstructor().newInstance();
        AtomicLong seedCursor = new AtomicLong(seed);
        PrintStream originalOut = System.out;
        try (PrintStream capturedOut = new PrintStream(new ByteArrayOutputStream())) {
            System.setOut(capturedOut);
            for (int i = 0; i < warmups; i++) {
                Object[] input = generateArguments(method, size, scaledParameter, seedCursor.getAndIncrement());
                resultSink = invoke(method, target, input);
            }
            List<Long> samples = new ArrayList<>(repetitions);
            List<Long> auxiliarySamples = new ArrayList<>(repetitions);
            if (mode == MeasurementMode.TIMING) {
                for (int i = 0; i < repetitions; i++) {
                    Object[] input = generateArguments(method, size, scaledParameter, seedCursor.getAndIncrement());
                    long start = System.nanoTime();
                    resultSink = invoke(method, target, input);
                    samples.add(System.nanoTime() - start);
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
                    Object[] input = generateArguments(method, size, scaledParameter, seedCursor.getAndIncrement());
                    System.gc();
                    long heapBefore = usedHeap();
                    long before = allocationBean.getThreadAllocatedBytes(threadId);
                    resultSink = invoke(method, target, input);
                    long after = allocationBean.getThreadAllocatedBytes(threadId);
                    samples.add(Math.max(0, after - before));
                    System.gc();
                    auxiliarySamples.add(Math.max(0, usedHeap() - heapBefore));
                }
            } else {
                for (int i = 0; i < repetitions; i++) {
                    Object[] input = generateArguments(method, size, scaledParameter, seedCursor.getAndIncrement());
                    EventCounter.reset();
                    resultSink = invoke(method, target, input);
                    samples.add(EventCounter.backEdges());
                    auxiliarySamples.add(EventCounter.methodCalls());
                }
            }
            return new WorkerSamples(samples, auxiliarySamples);
        } finally {
            System.setOut(originalOut);
        }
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

    private static Object[] generateArguments(Method method, int size, int scaledParameter, long seed) {
        Class<?>[] types = method.getParameterTypes();
        Type[] genericTypes = method.getGenericParameterTypes();
        Object[] arguments = new Object[types.length];
        for (int index = 0; index < types.length; index++) {
            int length = index == scaledParameter ? size : 1;
            arguments[index] = generate(types[index], genericTypes[index], length,
                    new SplittableRandom(seed + index * 0x9E3779B97F4A7C15L));
        }
        return arguments;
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
        if (type.isAssignableFrom(ArrayList.class) || type == Collection.class) {
            Class<?> elementType = listElementType(genericType);
            List<Object> values = new ArrayList<>(size);
            for (int i = 0; i < size; i++) values.add(elementType == String.class ? "v" + i : i);
            return values;
        }
        if (type == int.class || type == Integer.class) return size;
        if (type == long.class || type == Long.class) return (long) size;
        if (type == double.class || type == Double.class) return (double) size;
        if (type == float.class || type == Float.class) return (float) size;
        if (type == short.class || type == Short.class) return (short) size;
        if (type == byte.class || type == Byte.class) return (byte) Math.min(size, Byte.MAX_VALUE);
        if (type == boolean.class || type == Boolean.class) return false;
        if (type == char.class || type == Character.class) return 'a';
        if (!type.isPrimitive()) return null;
        throw new IllegalArgumentException("Unsupported parameter type: " + type.getTypeName());
    }

    private static Class<?> listElementType(Type type) {
        if (type instanceof ParameterizedType parameterized
                && parameterized.getActualTypeArguments().length == 1
                && parameterized.getActualTypeArguments()[0] instanceof Class<?> elementType) return elementType;
        return Integer.class;
    }
}
