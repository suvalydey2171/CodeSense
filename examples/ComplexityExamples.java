/** Small source-level checks for CodeSense. Use analyze for every method.
 * Profile only the positive examples with the documented small sizes.
 */
public class ComplexityExamples {
    public static int constant(int[] a) {
        return a.length;
    }

    public static long stride(int[] a) {
        long sum = 0;
        for (int i = 0; i < a.length; i += 2) sum += a[i];
        return sum;
    }

    public static long mixed(int[] a) {
        long sum = 0;
        for (int i = 0; i < a.length; i++) {
            for (long j = 1; j < a.length; j *= 2) sum += a[i] ^ a[(int) j];
        }
        return sum;
    }

    public static long squaredLog(int[] a) {
        long sum = 0;
        for (long i = 1; i < a.length; i *= 2) {
            for (long j = 1; j < a.length; j *= 2) sum += a[(int) i] ^ a[(int) j];
        }
        return sum;
    }

    // Negative control: analyze only. The counter cannot advance for a nonempty array.
    public static void stuck(int[] a) {
        for (int i = 0; i < a.length; i *= 2) { }
    }

    // These methods probe cases where an analyzer should give a bound or abstain.
    public static int labeledScan(int[] a) {
        int count = 0;
        scan: for (int i = 0; i < a.length; i++) {
            if (a[i] == 0) break scan;
            count++;
        }
        return count;
    }

    public static String buildString(int n) {
        String text = "";
        for (int i = 0; i < n; i++) text = text + "x";
        return text;
    }

    public static int reassigned(int n) {
        // Restrict n to 0..46340 so the Java int multiplication fits.
        n = n * n;
        int count = 0;
        for (int i = 0; i < n; i++) count++;
        return count;
    }
}
