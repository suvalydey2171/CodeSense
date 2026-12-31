import java.util.*;
import java.util.function.IntUnaryOperator;

/** Local scaling evidence for common JDK calls. Construction and data copying are outside timing. */
public class LibraryScaling {
    private static volatile int sink;

    public static void main(String[] args) {
        System.out.println("operation,n,calls,median_batch_ns,assumption");
        for (int n : new int[]{256, 512, 1024, 2048, 4096, 8192}) {
            var list = new ArrayList<Integer>();
            var map = new HashMap<Integer,Integer>();
            var set = new HashSet<Integer>();
            int[] values = new SplittableRandom(2171 + n).ints(n).toArray();
            for (int i = 0; i < n; i++) {
                list.add(values[i]);
                map.put(i, values[i]);
                set.add(i);
            }
            var linked = new LinkedList<>(list);
            String text = "a".repeat(n);
            measure("ArrayList.contains", n, 512, "miss", i -> list.contains(-i) ? 1 : 0);
            measure("LinkedList.get", n, 512, "middle", i -> linked.get(n/2 + i%3));
            measure("ArrayList.get", n, 4096, "random_access", i -> list.get(i % n));
            measure("ArrayList.size", n, 4096, "exact", i -> list.size());
            measure("HashMap.get", n, 4096, "ordinary_hashes", i -> map.get(i % n));
            measure("HashMap.containsKey", n, 4096, "ordinary_hashes", i -> map.containsKey(i % n) ? 1 : 0);
            measure("HashSet.contains", n, 4096, "ordinary_hashes", i -> set.contains(i % n) ? 1 : 0);
            measure("String.charAt", n, 4096, "indexed", i -> text.charAt(i % n));
            measure("String.length", n, 4096, "exact", i -> text.length());
            long[] arrays = new long[11], lists = new long[11];
            for (int j = 0; j < 16; j++) {
                var copy = new ArrayList<>(list);
                int[] data = values.clone();
                long start = System.nanoTime();
                Arrays.sort(data);
                long mid = System.nanoTime();
                Collections.sort(copy);
                long end = System.nanoTime();
                sink = data[0] ^ copy.get(0);
                if (j >= 5) {
                    arrays[j-5] = mid - start;
                    lists[j-5] = end - mid;
                }
            }
            emit("Arrays.sort", n, 1, "random", arrays);
            emit("Collections.sort", n, 1, "random", lists);
        }
    }

    private static void measure(String label, int n, int count, String assumption, IntUnaryOperator operation) {
        long[] durations = new long[11];
        for (int j = 0; j < 16; j++) {
            int total = 0;
            long start = System.nanoTime();
            for (int i = 0; i < count; i++) total += operation.applyAsInt(i);
            long elapsed = System.nanoTime() - start;
            sink = total;
            if (j >= 5) durations[j-5] = elapsed;
        }
        emit(label, n, count, assumption, durations);
    }

    private static void emit(String label, int n, int calls, String assumption, long[] durations) {
        Arrays.sort(durations);
        System.out.printf("%s,%d,%d,%d,%s%n", label, n, calls, durations[5], assumption);
    }
}
