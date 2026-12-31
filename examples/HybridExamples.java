import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;

public class HybridExamples {
    // Static example. Callers must supply at least n + 1 entries initialized to -1.
    public static long fibonacci(int n, long[] cache) {
        if (n <= 1) return n;
        if (cache[n] != -1) return cache[n];
        return cache[n] = fibonacci(n - 1, cache) + fibonacci(n - 2, cache);
    }

    public static int prefixSum(int[] input) {
        int[] prefix = new int[input.length];
        if (input.length > 0) prefix[0] = input[0];
        for (int i = 1; i < input.length; i++) prefix[i] = prefix[i - 1] + input[i];
        return input.length == 0 ? 0 : prefix[input.length - 1];
    }

    public static int sum(int[] a) {
        int result = 0;
        for (int i = 0; i < a.length; i++) result += a[i];
        return result;
    }

    public static int repeatedSum(int[] values) {
        int total = 0;
        for (int i = 0; i < values.length; i++) total += sum(values);
        return total;
    }

    public static int halve(int n) {
        if (n <= 1) return 1;
        return 1 + halve(n / 2);
    }

    public static int split(int n) {
        if (n <= 1) return 1;
        int result = 0;
        for (int i = 0; i < n; i++) result++;
        return result + split(n / 2) + split(n / 2);
    }

    public static int membership(ArrayList<Integer> values) {
        int hits = 0;
        for (int i = 0; i < values.size(); i++) {
            if (values.contains(i)) hits++;
        }
        return hits;
    }

    public static void sort(ArrayList<Integer> values) {
        Collections.sort(values);
    }

    public static int window(int[] a) {
        int left = 0;
        for (int right = 0; right < a.length; right++) {
            while (left < right && a[left] > a[right]) left++;
        }
        return left;
    }

    public static int converge(int[] a) {
        int left = 0;
        int right = a.length - 1;
        while (left < right) {
            if (a[left] < a[right]) left++;
            else right--;
        }
        return left;
    }

    public static int stack(int[] a) {
        Deque<Integer> pending = new ArrayDeque<>();
        for (int i = 0; i < a.length; i++) {
            while (!pending.isEmpty() && pending.peek() > a[i]) pending.pop();
            pending.push(a[i]);
        }
        return pending.size();
    }
}
